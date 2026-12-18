#!/bin/bash
set -e
if [ -z "$1" ]; then
    echo "usage: deploy.sh target"
    exit 1
fi
for f in *.jar; do
    echo "copying $f"
done
