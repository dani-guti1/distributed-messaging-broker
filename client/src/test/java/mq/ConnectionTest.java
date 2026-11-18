package mq;

import static org.junit.jupiter.api.Assertions.assertEquals;

import mqprot.MQSrv;
import org.junit.jupiter.api.Test;

/** Phase 1 of the spec: a client can locate the broker through the RMI registry. */
class ConnectionTest extends BrokerTestFixture {

  @Test
  void connectedClientCanQueryTheServiceVersion() throws Exception {
    connectClient("CL1");

    assertEquals(MQSrv.version, broker.getVersion());
    assertEquals(1, broker.getVersion());
  }

  @Test
  void clientKeepsTheNameItWasCreatedWith() throws Exception {
    MQClient client = connectClient("CL1");

    assertEquals("CL1", client.getName());
  }
}
