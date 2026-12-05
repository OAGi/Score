FROM mariadb:11.8.10

LABEL maintainer="Hakju Oh <hakju.oh@nist.gov>"

ENV MARIADB_DATABASE=oagi
ENV MARIADB_USER=oagi
ENV MARIADB_PASSWORD=oagi
ENV MARIADB_ROOT_PASSWORD=oagi

RUN apt-get -y update
RUN apt-get -y upgrade

VOLUME /var/lib/mysql

ADD oagis.sql /docker-entrypoint-initdb.d/01-oagis.sql
# Grants the application account the schemas that a release package load goes through. Sourced at the first start before oagis.sql
# (files run in name order, after the user is created); it does not run for a volume that exists.
ADD 00-grant-release-package-load.sh /docker-entrypoint-initdb.d/00-grant-release-package-load.sh
