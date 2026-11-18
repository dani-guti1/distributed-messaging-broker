plugins {
    application
}

dependencies {
    implementation(project(":common"))
}

application {
    // Interactive test console. The other example programs (Sender, Receiver)
    // are launched through scripts/run-client.sh.
    mainClass = "apps.Test"
}
