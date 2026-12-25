import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Loopback-only demo host. A random capability identifies one ephemeral room. */
public final class Labs {
    private static final Map<String,List<byte[]>> rooms = new HashMap<>();
    private static final Map<String,Long> expires = new HashMap<>();
    private static int used;

    public static void main(String[] args) throws Exception {
        int port = args.length == 0 ? 8090 : Integer.parseInt(args[0]);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",port),32);
        server.createContext("/", x -> {
            try(x) {
                String base="127.0.0.1:"+port;
                if (!base.equals(x.getRequestHeaders().getFirst("Host"))) { status(x,403); return; }
                serve(x,Path.of("."),"servicedesk",x.getRequestURI().getPath().substring(1),"http://"+base);
            }
        });
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        startCleanup();
        server.start();
        System.out.println("http://127.0.0.1:"+port+"/");
    }

    static void startCleanup() {
        Executors.newSingleThreadScheduledExecutor().scheduleAtFixedRate(Labs::expire,1,1,TimeUnit.MINUTES);
    }

    static void status(HttpExchange x,int code) throws IOException {
        x.sendResponseHeaders(code,-1);
    }

    static void serve(HttpExchange x,Path dir,String app,String file,String origin) throws IOException {
        var headers=x.getResponseHeaders();
        headers.set("Cache-Control","no-store");
        headers.set("X-Content-Type-Options","nosniff");
        headers.set("Referrer-Policy","no-referrer");
        headers.set("Content-Security-Policy","default-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'none'; style-src 'self' 'unsafe-inline'; connect-src 'self'"+(app.equals("skylens")?" https://api.open-meteo.com":""));
        if (file.equals("events")) { events(x,app,origin); return; }
        if(file.isEmpty()) file="index.html";
        String mime=switch(file) {
            case "index.html" -> "text/html";
            case "app.js" -> "text/javascript";
            case "style.css" -> "text/css";
            case "model.json" -> "application/json";
            default -> "";
        };
        if(mime.isEmpty() || !Files.isRegularFile(dir.resolve(file))) { status(x,404); return; }
        if(!Set.of("GET","HEAD").contains(x.getRequestMethod())) { status(x,405); return; }
        headers.set("Content-Type",mime+"; charset=utf-8");
        if(x.getRequestMethod().equals("HEAD")) { status(x,200); return; }
        byte[] bytes=Files.readAllBytes(dir.resolve(file));
        x.sendResponseHeaders(200,bytes.length);
        x.getResponseBody().write(bytes);
    }

    static synchronized void expire() {
        long now=System.currentTimeMillis();
        for(String key:new ArrayList<>(expires.keySet())) {
            if(expires.get(key)<=now) drop(key);
        }
    }

    private static void drop(String key) {
        expires.remove(key);
        var removed=rooms.remove(key);
        if(removed!=null) for(byte[] bytes:removed) used-=bytes.length;
    }

    private static synchronized int change(String key,byte[] bytes,boolean replace) {
        expire();
        if(bytes.length==0) { drop(key); return 204; }
        if(used+bytes.length>12_000_000 || rooms.size()>=1500) return 429;
        if(replace) drop(key);
        var rows=rooms.computeIfAbsent(key,k->new ArrayList<>());
        if(rows.size()>=200) return 429;
        rows.add(bytes);
        used+=bytes.length;
        expires.putIfAbsent(key,System.currentTimeMillis()+1800000);
        return 204;
    }

    private static synchronized List<byte[]> read(String key,int offset) {
        expire();
        var data=rooms.getOrDefault(key,List.of());
        return List.copyOf(data.subList(Math.min(offset,data.size()),data.size()));
    }

    static void events(HttpExchange x,String app,String origin) throws IOException {
        var h=x.getRequestHeaders();
        String token=h.getFirst("X-Room");
        if(!Set.of("relay","boardroom","pocketvault","servicedesk").contains(app)
                || token==null || !token.matches("[a-f0-9-]{36}")) { status(x,400); return; }
        String key=app+":"+token;
        if(x.getRequestMethod().equals("GET")) {
            String start=Objects.toString(h.getFirst("X-Offset"),"0");
            if(!start.matches("[0-9]{1,3}")) { status(x,400); return; }
            var rows=read(key,Integer.parseInt(start));
            x.getResponseHeaders().set("Content-Type","text/plain; charset=utf-8");
            if(rows.isEmpty()) {status(x,204);return;}
            x.sendResponseHeaders(200,0);
            var out=x.getResponseBody();
            for(byte[] row:rows) {out.write(row);out.write(10);}
            return;
        }
        if(!origin.equals(h.getFirst("Origin"))) {status(x,403);return;}
        boolean vault=app.equals("pocketvault");
        if(vault && x.getRequestMethod().equals("DELETE")) {status(x,change(key,new byte[0],true));return;}
        if(!x.getRequestMethod().equals("POST")) {status(x,405);return;}
        int max=vault?380000:12000;
        byte[] row=x.getRequestBody().readNBytes(max+1);
        if(row.length==0 || row.length>max || new String(row,UTF_8).contains("\n")) {status(x,413);return;}
        status(x,change(key,row,vault));
    }
}

