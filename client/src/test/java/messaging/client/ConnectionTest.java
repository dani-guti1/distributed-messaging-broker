package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import messaging.protocol.MessageServer;
import org.junit.jupiter.api.Test;

/** Phase 1 of the spec: a client can locate the broker through the RMI registry. */
class ConnectionTest extends BrokerTestFixture {

  @Test
  void connectedClientCanQueryTheServiceVersion() throws Exception {
    connectClient("CL1");

    assertEquals(MessageServer.PROTOCOL_VERSION, broker.getProtocolVersion());
    assertEquals(1, broker.getProtocolVersion());
  }

  @Test
  void clientKeepsTheNameItWasCreatedWith() throws Exception {
    MQClient client = connectClient("CL1");

    assertEquals("CL1", client.getName());
  }

  @Test
  void connectingWithoutARegistryThrowsRemoteException() throws Exception {
    MQClient client = createClient("CL1");
    String portWithoutRegistry = Integer.toString(findFreePort());

    assertThrows(RemoteException.class, () -> client.MQconnect("localhost", portWithoutRegistry));
  }

  @Test
  void connectingToARegistryWithoutABrokerThrowsNotBoundException() throws Exception {
    MQClient client = createClient("CL1");
    int emptyRegistryPort = findFreePort();
    Registry emptyRegistry = LocateRegistry.createRegistry(emptyRegistryPort);
    try {
      assertThrows(
          NotBoundException.class,
          () -> client.MQconnect("localhost", Integer.toString(emptyRegistryPort)));
    } finally {
      UnicastRemoteObject.unexportObject(emptyRegistry, true);
    }
  }
}
