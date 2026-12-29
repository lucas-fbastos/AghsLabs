CREATE DATABASE dotacodex;
CREATE USER dotaapp WITH PASSWORD 'change-me';
GRANT ALL ON ALL TABLES IN SCHEMA public TO dotaapp;
GRANT ALL ON DATABASE dotacodex TO dotaapp;