# Security policy

## Reporting a vulnerability

Please don't open a public issue for a security problem. Report it privately through
[GitHub's private vulnerability reporting](https://github.com/alok-debnath/Parlo/security/advisories/new)
(the **Report a vulnerability** button on the Security tab).

Say what you found, which Parlo version and build (GitHub, F-Droid or Google Play) and which
Android version it affects, and how to reproduce it. You will get a reply within a week. Once a fix
is released, the advisory is published with credit to you, unless you'd rather stay anonymous.

## Supported versions

Only the latest release gets security fixes.

## Scope

Of most interest: anything that lets another app or a nearby device reach Parlo's call recorder,
its wireless debugging pairing or the shell-user recorder process; leaks of call logs, contacts,
messages or recordings; and exported components that accept untrusted intents.
