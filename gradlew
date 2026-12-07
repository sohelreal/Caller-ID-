#!/usr/bin/env sh
DEFAULT_JVM_OPTS='"-Xmx64m" "-Xms64m"'
APP_BASE_NAME=`basename "$0"`
APP_HOME=`pwd -P`
GRADLE_OPTSArray=()
while [ $# -gt 0 ] ; do
    GRADLE_OPTSArray=( "${GRADLE_OPTSArray[@]}" "$1" )
    shift
done
exec gradle "${GRADLE_OPTSArray[@]}"
