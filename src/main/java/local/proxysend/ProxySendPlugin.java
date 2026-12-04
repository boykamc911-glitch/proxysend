package local.proxysend;

import com.sun.net.httpserver.HttpServer;
import dev.waterdog.waterdogpe.network.serverinfo.ServerInfo;
import dev.waterdog.waterdogpe.player.ProxiedPlayer;
import dev.waterdog.waterdogpe.plugin.Plugin;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

public class ProxySendPlugin extends Plugin {

  private HttpServer http;
  private String key;

  @Override
  public void onEnable() {
    try {
      File dir = getDataFolder();
      dir.mkdirs();
      File cfg = new File(dir, "config.properties");
      Properties p = new Properties();
      if (!cfg.exists()) {
        p.setProperty("key", "change-me");
        p.setProperty("port", "19200");
        try (FileOutputStream o = new FileOutputStream(cfg)) {
          p.store(o, "ProxySend config");
        }
      }
      try (FileInputStream i = new FileInputStream(cfg)) {
        p.load(i);
      }
      key = p.getProperty("key", "change-me").trim();
      int port = Integer.parseInt(p.getProperty("port", "19200").trim());

      if (key.isEmpty() || key.equals("change-me")) {
        getLogger().error("ProxySend: set a real key in config.properties, then restart. Not started.");
        return;
      }

      http = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 0);
      http.createContext("/send", ex -> {
        int code = 200;
        String msg = "ok";
        try {
          Map<String, String> q = parse(ex.getRequestURI().getRawQuery());
          String k = q.getOrDefault("key", "");
          if (!MessageDigest.isEqual(k.getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8))) {
            code = 403;
            msg = "bad key";
          } else {
            String name = q.getOrDefault("player", "");
            String srv = q.getOrDefault("server", "");
            ServerInfo info = getProxy().getServerInfo(srv);
            ProxiedPlayer target = null;
            for (ProxiedPlayer pl : getProxy().getPlayers().values()) {
              if (pl.getName().equalsIgnoreCase(name)) {
                target = pl;
                break;
              }
            }
            if (info == null) {
              code = 404;
              msg = "no such server";
            } else if (target == null) {
              code = 404;
              msg = "no such player";
            } else {
              target.connect(info);
            }
          }
        } catch (Exception e) {
          code = 500;
          msg = "error";
        }
        byte[] b = msg.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(code, b.length);
        ex.getResponseBody().write(b);
        ex.close();
      });
      http.start();
      getLogger().info("ProxySend listening on 127.0.0.1:" + port);
    } catch (Exception e) {
      getLogger().error("ProxySend failed to start: " + e);
    }
  }

  @Override
  public void onDisable() {
    if (http != null) http.stop(0);
  }

  private static Map<String, String> parse(String raw) throws Exception {
    Map<String, String> m = new HashMap<>();
    if (raw == null) return m;
    for (String part : raw.split("&")) {
      int i = part.indexOf('=');
      if (i < 0) continue;
      m.put(URLDecoder.decode(part.substring(0, i), "UTF-8"),
            URLDecoder.decode(part.substring(i + 1), "UTF-8"));
    }
    return m;
  }
}
