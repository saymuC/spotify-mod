# ADR 004: protect the audio and Party domain
Accepted. UI work may not modify the coordinator, transport, synchronization,
audio engines/resolvers/decoders, authentication or Party command validation.
Only public snapshots and existing commands may be used by future bindings.
The UI scope check is an allowlist for the unified UI branch. Unlisted production
changes fail closed; additional UI entrypoint integration requires an explicit,
reviewed scope extension. Existing CI remains intact. Exceptions to protected
domain code require owner approval before changes.
