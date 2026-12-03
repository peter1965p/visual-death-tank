-- Haushaltsbuch (ab 0.7.0): Einkäufe abgleichen und Belegfotos sichern. Einmal als postgres ausführen:
--   psql -d deathroute -v ON_ERROR_STOP=1 -f haushalt.sql
-- Das Handy darf Fotos nur lesen und hinzufügen, nie ändern oder löschen.
begin;
create table if not exists belegfotos (
    name text primary key,
    eintrag text not null,
    bild bytea not null check (octet_length(bild) <= 8000000),
    erstellt timestamptz not null default now()
);
grant select, insert on belegfotos to vdtank;
drop policy if exists vdtank_nur_belege on eintraege;
create policy vdtank_nur_belege on eintraege to vdtank
    using (art in ('tankung', 'garantie', 'einkauf')) with check (art in ('tankung', 'garantie', 'einkauf'));
-- Der Desktop-Benutzer von Route liest die Fotos (Visual Death Haushalt)
do $$ begin
    if exists (select from pg_roles where rolname = 'deathroute') then grant select on belegfotos to deathroute; end if;
end $$;
commit;
