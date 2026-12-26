#!/usr/bin/env python3
"""Exercise the hosted metadata protocol with two temporary synthetic clients."""
import json
import secrets
import sys
import urllib.request
import uuid

origin = sys.argv[1].rstrip("/")
host, guest = secrets.token_hex(32), secrets.token_hex(32)
track = dict(uri="spotify:track:0000000000000000000001", title="Synthetic fixture",
             artist="Fixture", art="", durationMs=180000)


def send(token, premium, action, **fields):
    command = dict(version=6, requestId=str(uuid.uuid4()), action=action,
                   value=0, flag=False, capacity=0)
    command.update(fields)
    data = json.dumps(dict(name="CI fixture", command=command, premium=premium)).encode()
    request = urllib.request.Request(origin + "/v1/room", data=data,
                                     headers={"Authorization": "Bearer " + token,
                                              "Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=30) as response:
        result = json.load(response)
    assert result["epoch"]
    snapshot = result["snapshot"]
    assert not snapshot.get("error"), snapshot.get("error")
    return snapshot


with urllib.request.urlopen(origin + "/healthz", timeout=120) as response:
    assert response.status == 200
room_id = None
pin = str(secrets.randbelow(9000) + 1000)
try:
    room = send(host, True, "CREATE", name="CI health fixture", capacity=2,
                permission="ALLOW", pin=pin,
                track=track, value=42000, flag=True)["room"]
    room_id = room["id"]
    # Protected room prevents unrelated players joining the temporary fixture.
    assert room["playing"] and room["current"]["track"] == track
    joined = send(guest, False, "JOIN", target=room_id, pin=pin)["room"]
    assert joined["id"] == room_id and len(joined["members"]) == 2
    assert joined["current"]["track"] == track and joined["positionMs"] >= 42000
    assert any(not member["premium"] for member in joined["members"])
    send(host, True, "PAUSE")
    assert not send(guest, False, "LIST")["room"]["playing"]
    send(guest, False, "LEAVE")
    print("PASS: public HTTPS coordinator, automatic identity, two clients, metadata and pause synchronization")
finally:
    if room_id:
        send(host, True, "CLOSE", flag=True)
