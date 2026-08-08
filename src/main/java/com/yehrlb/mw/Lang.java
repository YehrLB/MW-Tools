package com.yehrlb.mw;

import cn.nukkit.plugin.PluginBase;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Properties;

public final class Lang {

  private final Properties messages = new Properties();

  public void load(PluginBase plugin, String language) {
    String code = normalize(language);
    Properties loaded = new Properties();
    if (!tryFile(plugin, code, loaded)) {
      tryResource(plugin, code, loaded);
    }
    if (loaded.isEmpty() && !"en".equals(code)) {
      tryResource(plugin, "en", loaded);
    }
    messages.clear();
    messages.putAll(loaded);
    copyDefaults(plugin);
  }

  public String t(String key) {
    String value = messages.getProperty(key);
    return value != null ? value : key;
  }

  public String t(String key, Object... args) {
    String value = t(key);
    for (int i = 0; i < args.length; i++) {
      value = value.replace("{" + i + "}", String.valueOf(args[i]));
    }
    return value;
  }

  public static String normalize(String language) {
    if (language == null || language.isBlank()) {
      return "en";
    }
    String lower = language.trim().toLowerCase(Locale.ROOT);
    if (lower.startsWith("uk") || lower.startsWith("ua")) {
      return "uk";
    }
    if (lower.startsWith("ru")) {
      return "ru";
    }
    return "en";
  }

  private static boolean tryFile(PluginBase plugin, String code, Properties into) {
    var file = plugin.getDataFolder().toPath().resolve("lang").resolve(code + ".properties");
    if (!Files.isRegularFile(file)) {
      return false;
    }
    try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
      into.load(reader);
      return !into.isEmpty();
    } catch (Exception ignored) {
      return false;
    }
  }

  private static void tryResource(PluginBase plugin, String code, Properties into) {
    try (InputStream in = plugin.getResource("lang/" + code + ".properties")) {
      if (in == null) {
        return;
      }
      try (var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
        into.load(reader);
      }
    } catch (Exception ignored) {
    }
  }

  private static void copyDefaults(PluginBase plugin) {
    try {
      var dir = plugin.getDataFolder().toPath().resolve("lang");
      Files.createDirectories(dir);
      for (String code : new String[]{"en", "uk", "ru"}) {
        var target = dir.resolve(code + ".properties");
        if (Files.exists(target)) {
          continue;
        }
        try (InputStream in = plugin.getResource("lang/" + code + ".properties")) {
          if (in != null) {
            Files.copy(in, target);
          }
        }
      }
    } catch (Exception ignored) {
    }
  }
}
