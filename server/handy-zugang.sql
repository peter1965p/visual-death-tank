-- Eigener Datenbank-Benutzer für das Handy. Er sieht und ändert nur Tankungen und Garantien,
-- darf nichts löschen und nichts am Aufbau ändern. Einmal als postgres ausführen:
--   psql -d deathroute -f handy-zugang.sql
--   psql -d deathroute -c '\password vdtank'      (Passwort eintippen, steht dann nirgends im Klartext)
-- Dazu in pg_hba.conf (Netz anpassen), danach PostgreSQL neu laden:
--   hostssl  deathroute  vdtank  192.168.x.0/24  scram-sha-256
create role vdtank login;
grant connect on database deathroute to vdtank;
grant usage on schema public to vdtank;
grant select, insert, update on eintraege to vdtank;
alter table eintraege enable row level security;
drop policy if exists vdtank_nur_belege on eintraege;
create policy vdtank_nur_belege on eintraege to vdtank
    using (art in ('tankung', 'garantie', 'einkauf')) with check (art in ('tankung', 'garantie', 'einkauf'));
