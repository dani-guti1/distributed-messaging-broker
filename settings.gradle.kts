rootProject.name = "distributed-messaging-broker"

// common: remote interfaces shared by both sides (the wire contract).
// broker: the server process that routes messages.
// client: the client library plus the example applications.
include("common", "broker", "client")
