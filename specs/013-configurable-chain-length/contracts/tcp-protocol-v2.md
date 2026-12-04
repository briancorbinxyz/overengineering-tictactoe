# Contract: TCP Protocol v2

**Scope**: Network message format between GameServer and GameClient

## Version Negotiation

- Protocol version bumped from 1 to 2
- v2 clients receiving v1 messages: default chainLength to board dimension
- v1 clients receiving v2 messages: reject with graceful error (unrecognized version)

## Message Formats

### Start Message (v2)

```json
{
  "version": 2,
  "message": "start",
  "assignedPlayerMarker": "X"
}
```

No new field. The server sends the start message as each player's transport opens, which is
before the game and its board exist, so it has no chain length to send. Every nextMove message
carries it instead, in its board. (An earlier draft of this contract put `chainLength` here; the
server could not fill it in, and no client read it.) A start message that does carry
`chainLength` still parses.

### NextMove Message (v2)

```json
{
  "version": 2,
  "message": "nextMove",
  "state": {
    "board": {
      "dimension": 5,
      "chainLength": 3,
      "content": ["X", null, "O", ...]
    },
    "playerMarkers": ["X", "O"],
    "currentPlayerIndex": 0
  }
}
```

**New field in board**: `chainLength` — included in board serialization.

### Exit Message (unchanged)

```json
{}
```

## Backward Compatibility

| Sender | Receiver | Behavior |
|--------|----------|----------|
| v2 server | v2 client | Full support — chainLength transmitted with every board and used |
| v2 server | v1 client | Client rejects v2 start message (unknown version) |
| v1 server | v2 client | Client defaults chainLength to board dimension |
