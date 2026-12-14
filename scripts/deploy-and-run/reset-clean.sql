-- Full reset without seed data: recreates the public schema, so the next start of the application applies every changelog again, the configured administrator included.
DROP SCHEMA public CASCADE;
CREATE SCHEMA public;
