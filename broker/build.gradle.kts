plugins {
    application
}

dependencies {
    implementation(project(":common"))
}

application {
    mainClass = "messaging.broker.Broker"
}
