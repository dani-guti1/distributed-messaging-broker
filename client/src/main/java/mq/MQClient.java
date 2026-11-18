// Clase de cliente que proporciona los métodos local del API
package mq;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.rmi.RemoteException;
import java.rmi.NotBoundException;
import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.io.ObjectOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ObjectInputStream;
import mqprot.MQSrv;
import mqprot.Client;
import mqprot.Queue;
import java.util.List;
import java.util.LinkedList;


public class MQClient extends UnicastRemoteObject implements Client  {
    public static final long serialVersionUID=1234567890L;

    private String name;
    private java.util.Queue<Message> messageQueue = new LinkedList<>(); // Message es la clase que ya esta definida y que contiene nombre_de_cola + byte[]
    private MQSrv broker;


    // constructor
    public MQClient(String name) throws RemoteException {
        this.name = name;
    }



    public String getName() throws RemoteException {
        return name;
    }



    public synchronized void deliver(String queue, byte[] m) throws RemoteException {
        messageQueue.add(new Message(queue, m));
        // Creo que otra buena idea seria que aqui se llame al broker con la funcion incrementar_carga() ***********************
    }



    public synchronized Message poll() throws RemoteException { // He anadido esto de THROWS REMOTEEXCEPTION
        // Debo llamar a ack() del Broker aqui *********************************************************************************
        // broker.ack(this);
        return messageQueue.poll();
    }



    public MQSrv MQconnect(String host, String port) throws RemoteException, NotBoundException {
        try {
            // localiza el registry en la máquina y puerto especificados
            Registry registry = LocateRegistry.getRegistry(host, Integer.parseInt(port));
            // obtiene una referencia remota al servicio BROKER
            MQSrv srv = (MQSrv) registry.lookup("MQ");
            this.broker = srv;
            return srv;
        }
        catch (RemoteException | NotBoundException e) {
            //throw e;
            System.err.println("Error al conectarse con el Broker:"); e.printStackTrace(); return null;
        }
    }



    // función que serializa un objeto en un array de bytes
    public byte [] serializeMessage(Object o) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ObjectOutputStream oos = new ObjectOutputStream(bos);
        oos.writeObject(o);
        return bos.toByteArray();
    }
}
