# ADR 001: retain a shared component tree
Accepted for foundation. A single tree avoids duplicate screen geometry. A scene
owns interaction, layout is invalidated on change and rendering is backend-driven.
Reject duplicated native widgets and embedded browsers because of parity/performance.
Keep the old screens until both game hosts and real screenshot tests are ready.
