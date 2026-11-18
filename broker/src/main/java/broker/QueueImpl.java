// Servidor que implementa la interfaz remota Queue
package broker;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.Collection;
import mqprot.Queue;
import mqprot.QueueType;
import mqprot.Client;
import java.util.List;
import java.util.ArrayList;

class QueueImpl extends UnicastRemoteObject implements Queue  {
    public static final long serialVersionUID=1234567890L;
    private String name;
    private QueueType type;
    private Broker broker;
    private List<Client> clientes = new ArrayList<>();


    public QueueImpl(Broker b, String qname, QueueType qtype) throws RemoteException {
        super(); // RMI requirement
        this.broker = b;
        this.name = qname;
        this. type = qtype;
    }



    public String getName() throws RemoteException {
        return name;
    }



    public QueueType getQueueType() throws RemoteException {
        return type;
    }



    public void bind(Client cl) throws RemoteException {
        if(!clientes.contains(cl)){ // si el cliente no está ya asociado
            clientes.add(cl);
        }
    }



    public void unbind(Client cl) throws RemoteException {
        clientes.remove(cl);
    }



    public Collection <Client> clientList() throws RemoteException {
        return new ArrayList<>(clientes); // importante devolver una copia
    }



    public void send(byte[] m) throws RemoteException {
        if(type == QueueType.PUBSUB){
            for(Client cl : clientes){
                cl.deliver(name, m);
                broker.incrementar_carga(cl); // Notifica al Broker que ha mandado un mensaje a este cliente para que actualice el valor de su carga de mensajes incrementandolo
            }
        }
        else if(type == QueueType.PRODCONS){
            if(!clientes.isEmpty()){
                Client menor = broker.getMenorCarga(clientes);
                menor.deliver(name, m);
                broker.incrementar_carga(menor);
            }
        }
    }
}
