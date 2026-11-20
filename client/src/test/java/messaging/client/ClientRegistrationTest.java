package messaging.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Phase 2 of the spec: the broker keeps the list of clients that receive broadcasts. */
class ClientRegistrationTest extends BrokerTestFixture {

  @Test
  void addedClientsAppearInTheClientList() throws Exception {
    connectAndAddClient("CL1");
    connectAndAddClient("CL2");

    assertEquals(List.of("CL1", "CL2"), namesOf(broker.registeredClients()));
  }

  @Test
  void removedClientDisappearsFromTheClientList() throws Exception {
    MQClient first = connectAndAddClient("CL1");
    MQClient second = connectAndAddClient("CL2");

    broker.removeClient(second);
    assertEquals(List.of("CL1"), namesOf(broker.registeredClients()));

    broker.removeClient(first);
    assertTrue(broker.registeredClients().isEmpty());
  }

  @Test
  void addingTheSameClientTwiceRegistersItOnce() throws Exception {
    MQClient client = connectAndAddClient("CL1");

    broker.addClient(client);

    assertEquals(List.of("CL1"), namesOf(broker.registeredClients()));
  }

  @Test
  void connectingDoesNotRegisterTheClient() throws Exception {
    connectClient("CL1");

    assertTrue(broker.registeredClients().isEmpty());
  }
}
