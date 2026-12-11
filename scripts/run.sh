#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

mvn -q compile org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies

exec java -cp 'target/classes:target/dependency/*' Server
