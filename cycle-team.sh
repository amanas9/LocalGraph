#!/bin/sh
# Reuse the same checkout, Neo4j configuration and task identity in every session.
set -eu
cd "$(dirname "$0")"
exec java -Dlocalgraph.env=.env -Dlocalgraph.state=target/cycle-state \
    -jar target/localgraph/localgraph.jar task ../cycle-store "$@"
