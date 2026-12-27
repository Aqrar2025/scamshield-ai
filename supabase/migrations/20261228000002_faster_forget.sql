-- Reads the phone's hash once per delete instead of once per row.
alter policy api_forgets_own on scamshield.reports using (reporter_hash = (select nullif(current_setting('scamshield.reporter', true), '')));
