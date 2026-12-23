package demo;
import io.javalin.Javalin;
import io.javalin.http.*;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class App {
    record Plan(String code, String name, int price) {}
    record Session(int clientId, Instant expires) {}   // clientId 0 = parlour staff
    static final List<Plan> PLANS = new ArrayList<>();
    static final Map<String,Session> SESSIONS = new ConcurrentHashMap<>();
    static final Map<String,Integer> FAILS = new ConcurrentHashMap<>();
    static final boolean MULTIPLE = Boolean.parseBoolean(env("ALLOW_MULTIPLE", "true"));

    static String env(String k, String d) { return System.getenv().getOrDefault(k, d); }

    static {
        String[] cover = {"Ilunga (member)", "Ilunga nengane (member and child)", "Umndeni (family)", "Ilunga 60-80", "Ilunga 80 and above"};
        int[][] price = {{75,90,125,185,205}, {120,145,165,215,235}, {140,175,205,245,265}};
        for (int p = 0; p < 3; p++)
            for (int i = 0; i < 5; i++) { String l = "ABC".substring(p, p + 1); PLANS.add(new Plan(l + (i + 1), "Plan " + l + ": " + cover[i], price[p][i])); }
        PLANS.add(new Plan("BUS", "Plan Casket Bus", 290));
        PLANS.add(new Plan("CASKET", "Plan Casket", 250));
        PLANS.add(new Plan("COFFIN", "Plan Coffin", 180));
        PLANS.add(new Plan("DUTCH", "Plan Dutch", 260));
        PLANS.add(new Plan("MBUZI", "Plan Mbuzi", 110));
    }

    public static void main(String[] args) {
        String staffPassword = env("STAFF_PASSWORD", "demo-staff");
        Db.init();
        if (Db.query("select id from client").isEmpty()) addClient("Demo Client", "0000000000", "1234");
        var app = Javalin.create(c -> c.staticFiles.add("/public"));
        app.exception(IllegalArgumentException.class, (e, ctx) -> ctx.status(400).json(Map.of("error", e.getMessage())));

        app.get("/api/plans", ctx -> ctx.json(PLANS.stream().map(p -> Map.of("code", p.code(), "name", p.name(), "price", p.price())).toList()));

        app.post("/api/login", ctx -> {
            String user = field(ctx, "user"), secret = field(ctx, "secret");
            if (FAILS.getOrDefault(user, 0) >= 5) throw new IllegalArgumentException("Account locked. Ask the branch for help.");
            Integer id = null;
            if (user.equals("staff")) { if (secret.equals(staffPassword)) id = 0; }
            else for (var r : Db.query("select id, pin from client where phone=?", user))
                if (matches(secret, (String) r.get("pin"))) id = (Integer) r.get("id");
            if (id == null) { FAILS.merge(user, 1, Integer::sum); throw new IllegalArgumentException("Wrong login details."); }
            FAILS.remove(user);
            String token = UUID.randomUUID().toString();
            SESSIONS.put(token, new Session(id, Instant.now().plus(Duration.ofMinutes(30))));
            ctx.json(Map.of("token", token, "staff", id == 0));
        });

        app.get("/api/clients", ctx -> {
            int me = who(ctx);
            var clients = Db.query("select id, name, phone from client where ?=0 or id=? order by name", me, me);
            for (var c : clients) {
                var policies = Db.query("select id, plan_code from policy where client_id=? order by id", c.get("id"));
                for (var p : policies) {
                    p.put("plan", plan((String) p.get("plan_code")).name());
                    p.put("price", plan((String) p.get("plan_code")).price());
                    p.put("beneficiaries", Db.query("select name, relation from beneficiary where policy_id=?", p.get("id")));
                    p.put("payments", Db.query("select id, amount, paid_for, method, paid_at from payment where policy_id=? order by id desc", p.get("id")));
                }
                c.put("policies", policies);
            }
            ctx.json(clients);
        });

        app.post("/api/clients", ctx -> {
            staffOnly(ctx);
            if (!"yes".equals(ctx.formParam("consent"))) throw new IllegalArgumentException("Client consent is required.");
            String phone = field(ctx, "phone"), pin = field(ctx, "pin");
            if (!phone.matches("\\d{10}") || !pin.matches("\\d{4,6}")) throw new IllegalArgumentException("Phone needs 10 digits, PIN 4 to 6.");
            addClient(field(ctx, "name"), phone, pin);
            ctx.json(Map.of("ok", true));
        });

        app.post("/api/policies", ctx -> {
            int me = who(ctx);
            int client = me == 0 ? number(ctx, "clientId") : me;
            String code = plan(field(ctx, "plan")).code();
            synchronized (App.class) {
                int count = Db.query("select id from policy where client_id=?", client).size();
                if (count >= (MULTIPLE ? 3 : 1)) throw new IllegalArgumentException("Plan limit reached.");
                Db.insert("insert into policy(client_id, plan_code) values(?,?)", client, code);
            }
            ctx.json(Map.of("ok", true));
        });

        app.post("/api/beneficiaries", ctx -> {
            staffOnly(ctx);
            Db.insert("insert into beneficiary(policy_id, name, relation) values(?,?,?)", number(ctx, "policyId"), field(ctx, "name"), field(ctx, "relation"));
            ctx.json(Map.of("ok", true));
        });

        // Online payments are SIMULATED. No card or bank details are collected.
        app.post("/api/payments", ctx -> {
            int me = who(ctx), policy = number(ctx, "policyId");
            var rows = Db.query("select client_id, plan_code from policy where id=?", policy);
            if (rows.isEmpty() || (me != 0 && !rows.get(0).get("client_id").equals(me))) throw new ForbiddenResponse();
            String month = YearMonth.parse(field(ctx, "month")).toString();
            int id = Db.insert("insert into payment(policy_id, amount, paid_for, method) values(?,?,?,?)",
                    policy, plan((String) rows.get(0).get("plan_code")).price(), month, me == 0 ? "CASH" : "ONLINE");
            ctx.json(Map.of("receipt", id));
        });

        app.start(Integer.parseInt(env("PORT", "7000")));
    }

    static Plan plan(String code) {
        return PLANS.stream().filter(p -> p.code().equals(code)).findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown plan."));
    }
    static String field(Context ctx, String key) {
        String v = ctx.formParam(key);
        if (v == null || v.isBlank()) throw new IllegalArgumentException("Missing: " + key);
        return v.trim();
    }
    static int number(Context ctx, String key) { return Integer.parseInt(field(ctx, key)); }
    static int who(Context ctx) {
        String t = ctx.header("Authorization");
        Session s = t == null ? null : SESSIONS.get(t);
        if (s == null || s.expires().isBefore(Instant.now())) throw new UnauthorizedResponse("Please log in again.");
        return s.clientId();
    }
    static void staffOnly(Context ctx) { if (who(ctx) != 0) throw new ForbiddenResponse(); }

    static void addClient(String name, String phone, String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        String s = Base64.getEncoder().encodeToString(salt);
        Db.insert("insert into client(name, phone, pin) values(?,?,?)", name, phone, s + ":" + hash(pin, salt));
    }
    static boolean matches(String pin, String stored) {
        String[] p = stored.split(":");
        return hash(pin, Base64.getDecoder().decode(p[0])).equals(p[1]);
    }
    static String hash(String pin, byte[] salt) {
        try {
            var spec = new PBEKeySpec(pin.toCharArray(), salt, 210_000, 256);
            return Base64.getEncoder().encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded());
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
