// Servidor que implementa la interfaz remota MQSrv
package broker;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import mqprot.MQSrv;
import mqprot.Queue;
import mqprot.QueueType;
import mqprot.Client;
import java.util.Collection;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;


public class Broker extends UnicastRemoteObject implements MQSrv  {
    public static final long serialVersionUID=1234567890L;
    
    private List<Client> clientes = new ArrayList<>();
    private Map<String, Queue> colas = new HashMap<>();
    private Map<Client, Integer> carga = new HashMap<>();


    public Broker() throws RemoteException {
    }
    public int getVersion() throws RemoteException {
        return MQSrv.version;
    }



    public synchronized void addClient(Client cl) throws RemoteException {
        if(!clientes.contains(cl)){
            clientes.add(cl);
            carga.put(cl, 0); // inicializo el cliente en el mapa de "carga"
        }
    }



    public synchronized void removeClient(Client cl) throws RemoteException {
        clientes.remove(cl);
        carga.remove(cl);
    }



    public Collection <Client> clientList() throws RemoteException {
        return new ArrayList<>(clientes); // Devuelvo copia serializable
    }



    public synchronized void broadcast(byte[] m) throws RemoteException {
        for(Client cl : clientes){
            cl.deliver(null, m);
            incrementar_carga(cl);
            // Tambien actualizar contador de mensajes si estas en Fase 8 mas adelante **********************************************
        }
    }



    public synchronized Queue createQueue(String name, QueueType qc) throws RemoteException {
        Queue aux = colas.get(name);

        if(aux == null){ // Si la cola no existe
            Queue q = new QueueImpl(this, name, qc);
            colas.put(name, q);
            return q;
        }

        if(aux.getQueueType().equals(qc)){
            return aux;
        }

        // si ya existe con distinto tipo, entonces ERROR
        return null;
    }


    // METODOS QUE EN VERDAD HACE LA COLA
    public synchronized void bind(String qname, Client cl) throws RemoteException{
        Queue aux = colas.get(qname);
        if(aux!=null){
            aux.bind(cl);
        }
    }


    public synchronized void unbind(String qname, Client cl) throws RemoteException{
        Queue aux = colas.get(qname);
        if(aux != null){
            aux.unbind(cl);
        }
    }


    public synchronized Collection<Client> queueClientList(String qname) throws RemoteException{
        Queue aux = colas.get(qname);
        if(aux != null){
            return aux.clientList();
        }
        else{
            return new ArrayList<>();
        }
    }
    // FIN DE METODOS QUE EN VERDAD HACE LA COLA



    public Collection <Queue> queueList() throws RemoteException {
        return new ArrayList<>(colas.values());
    }


    
    public Map <Client, Integer> clientsQueueLength() throws RemoteException {
        return new HashMap<>(carga); // se devuelve una copia para evitar modificacion externa
    }


    // Con este metodo incremento la carga del cliente
    public synchronized void ack(Client cl) throws RemoteException {
        if(carga.containsKey(cl)){
            int previo = carga.get(cl);
            carga.put(cl, previo - 1);
        }
    }


    // Este metodo lo anado yo. Con este metodo incremento la carga del cliente
    public synchronized void incrementar_carga(Client cl) throws RemoteException {
        if(carga.containsKey(cl)){
            int previo = carga.get(cl);
            carga.put(cl, previo + 1);
        }
    }



    // Este metodo lo anado yo, para obtener el cliente menos cargado de una Lista que me pasan (Para asi elegir para PRODCONS)
    public synchronized Client getMenorCarga(List<Client> lista) {
        Client menor = null;
        int min = Integer.MAX_VALUE;

        for (Client cl : lista) {
            int c = carga.get(cl); // obtengo el valor de cl
            if (c < min) {
                min = c;
                menor = cl;
            }
        }

        return menor;
    }






    static public void main (String args[])  {
        if (args.length!=1) {
            System.err.println("Usage: Broker registryPortNumber");
            return;
        }
        try {
            Broker brk = new Broker();
            Registry registry = LocateRegistry.getRegistry(Integer.parseInt(args[0]));
            registry.rebind("MQ", brk);
        }
        catch (Exception e) {
            System.err.println("Broker exception: " + e.toString());
            System.exit(1);
        }
    }

}
