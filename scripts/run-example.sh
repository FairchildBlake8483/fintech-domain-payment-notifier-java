#!/bin/sh
set -eu
classes="$(mktemp -d)"
trap 'rm -rf "$classes"' EXIT
javac -d "$classes" $(find src/main/java -name '*.java')
java -cp "$classes" fintech.mail.FintechMailExample "$@"
