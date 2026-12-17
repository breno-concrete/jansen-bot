-- Roda só na primeira inicialização do volume do Postgres (docker-entrypoint-initdb.d).
-- O banco do bot já é criado pelo POSTGRES_DB; aqui criamos o da Evolution API.
CREATE DATABASE evolution;
