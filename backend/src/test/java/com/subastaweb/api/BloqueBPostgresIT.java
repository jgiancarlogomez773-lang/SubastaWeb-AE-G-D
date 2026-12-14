package com.subastaweb.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.subastaweb.application.AuctionClosingService;
import com.subastaweb.application.BidService;
import com.subastaweb.domain.Role;
import com.subastaweb.domain.User;
import com.subastaweb.persistence.UserRepository;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="S3_LAB", matches="s3_http_[a-f0-9]{32}")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "server.address=127.0.0.1", "app.closing.scheduling-enabled=false"})
@ActiveProfiles("test")
class BloqueBPostgresIT {
    @Autowired JdbcTemplate db;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired AuctionClosingService closing;
    @Autowired BidService bids;
    @Autowired TransactionTemplate tx;
    @Autowired ObjectMapper json;
    @LocalServerPort int port;
    final HttpClient client=HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    final String[] cookies=new String[20];
    final long[] ids=new long[20];
    long seller;
    final List<String> log=new ArrayList<>();
    record Attempt(int actor,long amount,int status,String code,String time) {}

    long number(String sql,Object... args) {
        return db.queryForObject(sql,Long.class,args);
    }

    HttpResponse<String> request(String path,String cookie,String body) throws Exception {
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/"+path))
                .timeout(Duration.ofSeconds(30));
        if (body != null) {
            var csrf = request("auth/csrf", cookie, null);
            assertEquals(200, csrf.statusCode());
            if (cookie == null) cookie = csrf.headers().firstValue("set-cookie").orElseThrow().split(";", 2)[0];
            req.header("X-CSRF-TOKEN", json.readTree(csrf.body()).get("token").asText());
        }
        if(cookie!=null) req.header("Cookie",cookie);
        if(body!=null) req.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        return client.send(req.build(),HttpResponse.BodyHandlers.ofString());
    }

    void setup() throws Exception {
        assertEquals(System.getenv("S3_LAB"),db.queryForObject("select current_database()",String.class));
        assertEquals(1,number("select count(*) where inet_server_addr()='127.0.0.1' and inet_server_port()=?",
                Integer.parseInt(System.getenv("PGPORT"))));
        assertEquals("1,2,3,4,5,6,7,8",db.queryForObject(
                "select string_agg(version,',' order by installed_rank) from flyway_schema_history where success",String.class));
        assertEquals(0,number("select count(*) from auctions"));
        log.add("PostgreSQL "+db.queryForObject("show server_version",String.class)+" Flyway 1-8. HTTP loopback "+port);
        String secret=UUID.randomUUID().toString();
        String encoded=encoder.encode(secret);
        seller=users.save(new User("Vendedor laboratorio","seller@example.test",encoded,Role.USER)).getId();
        for(int i=0;i<20;i++) {
            String email="user"+i+"@example.test";
            ids[i]=users.save(new User("Comprador laboratorio",email,encoded,Role.USER)).getId();
            var login=request("auth/login",null,json.writeValueAsString(Map.of("email",email,"password",secret)));
            assertEquals(200,login.statusCode());
            cookies[i]=login.headers().firstValue("set-cookie").orElseThrow().split(";",2)[0];
            assertEquals(ids[i],json.readTree(request("auth/me",cookies[i],null).body()).path("id").asLong());
        }
        assertEquals(20,new HashSet<>(Arrays.asList(cookies)).size());
        log.add("20 sesiones independientes verificadas con /auth/me.");
    }

    long auction(String name) {
        return number("""
            insert into auctions(seller_id,category_id,title,description,starting_price,duration_hours,
                status,approved_at,starts_at,ends_at)
            values(?,(select min(id) from categories),?,'Laboratorio aislado de pujas',50000,24,
                'ACTIVA',now()-interval '1 minute',now()-interval '1 minute',now()+interval '1 hour')
            returning id
            """,seller,"Prueba "+name);
    }

    Attempt offer(long id,int i,long amount) throws Exception {
        var res=request("auctions/"+id+"/bids",cookies[i],"{\"amount\":"+amount+"}");
        var data=json.readTree(res.body());
        if(res.statusCode()==201) assertEquals(amount,data.path("amount").asLong());
        return new Attempt(i,amount,res.statusCode(),data.path("code").asText("-"),data.path("placedAt").asText(""));
    }

    <T> List<T> parallel(int n,java.util.function.IntFunction<Callable<T>> work) throws Exception {
        var start=new CyclicBarrier(n);
        var pool=Executors.newFixedThreadPool(n);
        try {
            List<Future<T>> results=new ArrayList<>();
            for(int i=0;i<n;i++) {
                var task=work.apply(i);
                results.add(pool.submit(() -> { start.await(15,TimeUnit.SECONDS); return task.call(); }));
            }
            List<T> out=new ArrayList<>();
            for(var f:results) out.add(f.get(45,TimeUnit.SECONDS));
            return out;
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(35,TimeUnit.SECONDS));
        }
    }

    void race(String name) throws Exception {
        long id=auction(name);
        List<Attempt> all=new ArrayList<>();
        if(name.equals("C")) {
            var seed=offer(id,0,60000);
            assertEquals(201,seed.status);
            all.add(seed);
        }
        all.addAll(parallel(20,i -> () -> offer(id,i,switch(name) {
            case "A" -> 50000;
            case "B" -> 50000+i*750;
            default -> 61000+i*500;
        })));
        log.add(name+" | comprador lógico | COP | HTTP | código | filas SQL | placedAt UTC");
        int ok=0;
        for(var a:all) {
            long rows=number("select count(*) from bids where auction_id=? and bidder_id=? and amount=?",id,ids[a.actor],a.amount);
            log.add(name+" | "+(a.actor+1)+" | "+a.amount+" | "+a.status+" | "+a.code+" | "+rows+" | "+a.time);
            if(a.status==201) {
                ok++;
                assertEquals(1,rows);
                assertEquals(1,number("select count(*) from bids where auction_id=? and bidder_id=? and amount=? and placed_at=?::timestamptz",
                        id,ids[a.actor],a.amount,a.time));
            } else {
                assertEquals(409,a.status);
                assertEquals("BID_BELOW_MINIMUM",a.code);
                assertEquals(0,rows);
            }
        }
        assertEquals(ok,number("select count(*) from bids where auction_id=?",id));
        if(name.equals("A")) assertEquals(1,ok);
        long max=all.stream().filter(a->a.status==201).mapToLong(Attempt::amount).max().orElseThrow();
        assertTrue(all.stream().mapToLong(Attempt::amount).max().orElseThrow()-max < 1000);
        var detail=request("auctions/"+id,null,null);
        assertEquals(200,detail.statusCode());
        var data=json.readTree(detail.body());
        assertEquals(max,data.path("currentPrice").asLong());
        assertEquals(max+1000,data.path("minNextBid").asLong());
        log.add(name+" concurrentes 201="+(ok-(all.size()-20))+" 409="+(all.size()-ok)+" SQL="+ok+" líder="+max+" mínimo="+(max+1000));
        closeTwice(id,max);
    }

    void closeTwice(long id,long max) throws Exception {
        db.update("update auctions set ends_at=clock_timestamp() where id=?",id);
        awaitDeadline(id);
        List<Boolean> result=parallel(2,i -> () -> closing.closeIfDue(id,Instant.now()));
        assertEquals(1,Collections.frequency(result,true));
        String snapshot="""
            select a.status,a.closed_at,a.winning_bid_id,e.* from auctions a join auction_status_events e
              on e.auction_id=a.id where a.id=? and e.event_type='FINALIZADA'
            """;
        var before=db.queryForMap(snapshot,id);
        assertEquals("FINALIZADA",before.get("status"));
        assertEquals(before.get("closed_at"),before.get("occurred_at"));
        assertNull(before.get("actor_user_id"));
        assertEquals(max,number("select coalesce(b.amount,0) from auctions a left join bids b on b.id=a.winning_bid_id where a.id=?",id));
        if(max==0) assertNull(before.get("winning_bid_id"));
        assertFalse(closing.closeIfDue(id,Instant.now()));
        var late=offer(id,1,max+51000);
        assertEquals(409,late.status);
        assertEquals("AUCTION_CLOSED",late.code);
        assertEquals(0,number("select count(*) from bids where auction_id=? and amount=?",id,late.amount));
        assertEquals(before,db.queryForMap(snapshot,id));
        log.add("Cierre doble "+result+" máximo="+max+" evento único, repetición estable. Tardía comprador 2 COP "+late.amount+" 409 AUCTION_CLOSED, SQL=0");
    }

    // Comprobar la precondición en ambos relojes antes de soltar la barrera.
    void awaitDeadline(long id) throws Exception {
        Instant end=db.queryForObject("select ends_at from auctions where id=?",java.sql.Timestamp.class,id).toInstant();
        long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
        while(Instant.now().isBefore(end) || number("select count(*) from auctions where id=? and ends_at>clock_timestamp()",id)>0) {
            assertTrue(System.nanoTime()<limit,"Vencimiento no alcanzado");
            Thread.sleep(10);
        }
    }

    // Mantener el bloqueo del registro aceptado hasta que el cierre Java esté esperando.
    void closingRace() throws Exception {
        long id=auction("carrera");
        db.update("update auctions set ends_at=clock_timestamp()+interval '2 seconds' where id=?",id);
        var accepted=new CountDownLatch(1);
        var pool=Executors.newSingleThreadExecutor();
        try {
            var future=pool.submit(() -> {
                assertTrue(accepted.await(10,TimeUnit.SECONDS));
                awaitDeadline(id);
                return closing.closeIfDue(id,Instant.now());
            });
            Long bid=tx.execute(status -> {
                var b=bids.place(id,ids[0],55500);
                accepted.countDown();
                long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
                while(number("select count(*) from pg_stat_activity where pg_backend_pid()=any(pg_blocking_pids(pid))")==0) {
                    assertTrue(System.nanoTime()<limit,"No se observó la espera del cierre");
                    db.execute("select pg_sleep(0.025), pg_stat_clear_snapshot()");
                }
                return b.getId();
            });
            assertTrue(future.get(10,TimeUnit.SECONDS));
            assertEquals(bid.longValue(),number("select winning_bid_id from auctions where id=?",id));
            log.add("Puja Java 55500 antes del límite. Bloqueo observado por pg_blocking_pids, cierre tras commit, ganador correcto.");
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(15,TimeUnit.SECONDS));
        }
    }

    void check(String label,String sql) {
        long errors=number(sql);
        log.add(label+" = "+errors);
        assertEquals(0,errors,label);
    }

    void integrity() {
        String finalized=" from auctions a where a.status='FINALIZADA' and ";
        check("Finalizadas con pujas válidas sin ganador","select count(*)"+finalized+
                "winning_bid_id is null and exists(select from bids where auction_id=a.id and placed_at<a.ends_at)");
        check("Ganador distinto del máximo válido","select count(*)"+finalized+
                "winning_bid_id is distinct from (select id from bids where auction_id=a.id and placed_at<a.ends_at order by amount desc,placed_at,id limit 1)");
        check("Ganador ajeno","select count(*) from auctions a join bids b on a.winning_bid_id=b.id where b.auction_id<>a.id");
        check("Sin fecha de cierre","select count(*)"+finalized+"closed_at is null");
        check("Tardías","select count(*) from bids b join auctions a on a.id=b.auction_id where b.placed_at>=a.ends_at");
        check("Autopujas","select count(*) from bids b join auctions a on a.id=b.auction_id where b.bidder_id=a.seller_id");
        check("Eventos de cierre duplicados o ausentes","""
            select count(*) from auctions a where
              (select count(*) from auction_status_events e where e.auction_id=a.id and event_type='FINALIZADA')
              <> case when a.status='FINALIZADA' then 1 else 0 end
            """);
        check("Incrementos incompatibles o duplicados","""
            select count(*) from (
              select b.amount,a.starting_price,a.min_increment,
              lag(b.amount) over(partition by b.auction_id order by b.placed_at,b.id) prev
              from bids b join auctions a on a.id=b.auction_id
            ) t where amount<coalesce(prev+min_increment,starting_price)
            """);
    }

    void plans() {
        long id=auction("rendimiento");
        // V6 activo durante toda la carga, veinte participantes rotativos.
        assertEquals(20000,db.update("""
            insert into bids(auction_id,bidder_id,amount)
            select ?,u.id,50000+1000*g from generate_series(0,19999) g
            join (select id,row_number() over(order by id)-1 n from users where id<>?) u
            on u.n=g%20 order by g
            """,id,seller));
        db.execute("analyze bids");
        var end=db.queryForObject("select ends_at from auctions where id=?",java.sql.Timestamp.class,id);
        String filter=" from bids where auction_id=? and placed_at<?";
        String fields="select id,amount,auction_id,bidder_id,placed_at";
        for(String sql:List.of(fields+filter+" order by amount desc,placed_at asc,id asc limit 1",
                fields+filter+" order by placed_at desc,id desc limit 12 offset 12",
                "select count(id)"+filter,
                "select bidder_id"+filter+" group by bidder_id order by min(placed_at),min(id)")) {
            log.add(sql);
            log.addAll(db.queryForList("explain (analyze,buffers) "+sql,String.class,id,end));
        }
    }

    @Test
    void integratedMatrix() throws Exception {
        try {
            setup();
            for(String name:List.of("A","B","C")) race(name);
            closeTwice(auction("vacía"),0);
            closingRace();
            integrity();
            plans();
            integrity();
        } finally {
            Files.write(Path.of("target","bloque-b.txt"),log);
        }
    }
}
