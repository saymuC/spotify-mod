# ADR 002: platform-specific backend, shared coordinates
Accepted contract only. Fabric must use its modern GUI pipeline, Forge its LWJGL 2
pipeline. Rendering APIs may appear only under platform roots, not shared UI.
Nested clipping and transform restoration are mandatory. Textures are prepared by
the platform outside render. Real adapters require verified mappings and fixtures.
