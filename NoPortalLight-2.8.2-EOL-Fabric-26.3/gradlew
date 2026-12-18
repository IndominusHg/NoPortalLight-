#!/usr/bin/env sh
# Convenience launcher; uses the installed Gradle 9.6.1, not the standard wrapper.
if [ -x "$HOME/Downloads/gradle-9.6.1-bin/gradle-9.6.1/bin/gradle" ]; then
  exec "$HOME/Downloads/gradle-9.6.1-bin/gradle-9.6.1/bin/gradle" "$@"
fi
exec gradle "$@"
