package demo;
import java.sql.*;
import java.util.*;

final class Db {
    static final String URL = App.env("DATABASE_URL", "jdbc:h2:./data/demo;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE");

    static List<Map<String,Object>> query(String sql, Object... args) {
        try (var c = DriverManager.getConnection(URL); var s = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) s.setObject(i + 1, args[i]);
            var out = new ArrayList<Map<String,Object>>();
            try (var r = s.executeQuery()) {
                var m = r.getMetaData();
                while (r.next()) {
                    var row = new LinkedHashMap<String,Object>();
                    for (int i = 1; i <= m.getColumnCount(); i++) {
                        Object v = r.getObject(i);
                        row.put(m.getColumnLabel(i), v == null || v instanceof Number ? v : v.toString());
                    }
                    out.add(row);
                }
            }
            return out;
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }

    static int insert(String sql, Object... args) {
        try (var c = DriverManager.getConnection(URL); var s = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < args.length; i++) s.setObject(i + 1, args[i]);
            s.executeUpdate();
            try (var k = s.getGeneratedKeys()) { k.next(); return k.getInt(1); }
        } catch (SQLException e) { throw new IllegalArgumentException("Could not save. It may already exist."); }
    }

    static void init() {
        String[] tables = {
            "client(id serial primary key, name varchar(80) not null, phone varchar(15) unique not null, pin varchar(200) not null, consent_at timestamp default current_timestamp)",
            "policy(id serial primary key, client_id int not null references client(id), plan_code varchar(20) not null)",
            "beneficiary(id serial primary key, policy_id int not null references policy(id), name varchar(80) not null, relation varchar(30) not null)",
            "payment(id serial primary key, policy_id int not null references policy(id), amount int not null, paid_for varchar(7) not null, method varchar(10) not null, paid_at timestamp default current_timestamp, unique(policy_id, paid_for))"
        };
        try (var c = DriverManager.getConnection(URL); var s = c.createStatement()) {
            for (String t : tables) s.execute("create table if not exists " + t);
        } catch (SQLException e) { throw new IllegalStateException(e); }
    }
}
