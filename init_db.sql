-- Set APP_DB_PASSWORD in .env; Docker Compose passes it to this script.
\getenv app_password APP_DB_PASSWORD
CREATE DATABASE dotacodex;
CREATE USER dotaapp WITH PASSWORD :'app_password';
GRANT ALL ON ALL TABLES IN SCHEMA public TO dotaapp;
GRANT ALL ON DATABASE dotacodex TO dotaapp