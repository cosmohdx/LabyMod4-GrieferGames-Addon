package de.cosmohdx.griefergames.i18n;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.cosmohdx.griefergames.GrieferGames;
import de.cosmohdx.griefergames.core.CloudRegionType;
import de.cosmohdx.griefergames.core.GrieferGamesConfig;
import de.cosmohdx.griefergames.feature.booster.BoosterHudWidget;
import de.cosmohdx.griefergames.feature.nickname.NicknameHudWidget;
import de.cosmohdx.griefergames.feature.payment.TransactionType;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.labymod.api.client.gui.hud.hudwidget.HudWidget;
import net.labymod.api.client.gui.hud.hudwidget.HudWidgetConfig;
import net.labymod.api.client.gui.screen.widget.widgets.input.ButtonWidget.ButtonSetting;
import net.labymod.api.client.gui.screen.widget.widgets.input.dropdown.DropdownWidget.DropdownEntryTranslationPrefix;
import net.labymod.api.client.gui.screen.widget.widgets.input.dropdown.DropdownWidget.DropdownSetting;
import net.labymod.api.configuration.loader.Config;
import net.labymod.api.configuration.loader.annotation.Exclude;
import net.labymod.api.configuration.settings.annotation.CustomTranslation;
import net.labymod.api.configuration.settings.annotation.SettingSection;
import net.labymod.api.util.MethodOrder;
import net.labymod.api.util.TextFormat;
import org.junit.jupiter.api.Test;

/**
 * Fails when a key that LabyMod or the addon looks up is missing from a language file.
 *
 * <p>Setting keys follow LabyMod's settings builder: every non-static, non-transient field
 * without {@code @Exclude} and every {@code @MethodOrder} method becomes a setting whose key is
 * the parent key plus the member name, unless {@code @CustomTranslation} replaces it. Members
 * whose key lies outside the addon namespace (for example the inherited LabyMod hud widget
 * settings) are skipped.
 *
 * <p>Hud widgets are found on the compiled classpath. Their ids come from the
 * {@code static final String ...ID} constants in the widget sources, because a widget class
 * cannot be initialised without a running LabyMod.
 */
class TranslationKeysTest {

  private static final String NAMESPACE = "griefergames";
  private static final List<String> LANGUAGES = List.of("de_de", "en_us");
  private static final Pattern WIDGET_ID = Pattern.compile(
      "static\\s+final\\s+String\\s+\\w*ID\\s*=\\s*\"([a-z0-9_]+)\"");
  private static final Pattern NAMESPACE_KEY = Pattern.compile(
      "namespace\\(\\)\\s*\\+\\s*\"(\\.[A-Za-z0-9_.]*[A-Za-z0-9_])\"\\s*\\)");
  private static final Pattern LITERAL_KEY = Pattern.compile(
      "(?:translate|translatable|i18n)\\(\\s*\"(" + NAMESPACE + "\\.[A-Za-z0-9_.]*[A-Za-z0-9_])\"");
  private static final Pattern PREFIX_CONSTANT = Pattern.compile(
      "static\\s+final\\s+String\\s+(\\w+)\\s*=\\s*\"(" + NAMESPACE + "\\.[A-Za-z0-9_.]*\\.)\"");

  private static final Map<String, Map<String, String>> TRANSLATIONS = new HashMap<>();

  @Test
  void everySettingIsTranslated() {
    Set<String> keys = new TreeSet<>();
    keys.add(NAMESPACE + ".settings.name");
    collectSettings(GrieferGamesConfig.class, NAMESPACE + ".settings", keys);
    assertFalse(keys.isEmpty());
    assertTranslated("Settings", keys);
  }

  @Test
  void everyHudWidgetIsTranslated() {
    Map<String, Class<?>> widgets = hudWidgets();
    assertFalse(widgets.isEmpty(), "No hud widgets found");
    Set<String> keys = new TreeSet<>();
    widgets.forEach((id, widgetClass) -> {
      String root = NAMESPACE + ".hudWidget." + id;
      keys.add(root + ".name");
      keys.add(root + ".description");
      collectSettings(widgetConfig(widgetClass), root, keys);
    });
    assertTranslated("Hud widgets", keys);
  }

  @Test
  void everyKeyUsedInCodeIsTranslated() {
    Set<String> keys = new TreeSet<>(scanSourceKeys());
    assertFalse(keys.isEmpty());
    keys.addAll(dynamicKeys());
    assertTranslated("Keys used in code", keys);
  }

  @Test
  void languageFilesContainTheSameKeys() {
    Set<String> reference = translations(LANGUAGES.get(0)).keySet();
    for (String language : LANGUAGES.subList(1, LANGUAGES.size())) {
      Set<String> other = translations(language).keySet();
      Set<String> onlyReference = new TreeSet<>(reference);
      onlyReference.removeAll(other);
      Set<String> onlyOther = new TreeSet<>(other);
      onlyOther.removeAll(reference);
      assertEquals(Set.of(), onlyReference, "Only in " + LANGUAGES.get(0) + ", missing in " + language);
      assertEquals(Set.of(), onlyOther, "Only in " + language + ", missing in " + LANGUAGES.get(0));
    }
  }

  private static void collectSettings(Class<?> configClass, String parentKey, Set<String> keys) {
    String classPrefix = classTranslationPrefix(configClass);
    for (Class<?> type = configClass; type != null && type != Object.class; type = type.getSuperclass()) {
      for (Field field : type.getDeclaredFields()) {
        int modifiers = field.getModifiers();
        if (Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers)
            || field.isAnnotationPresent(Exclude.class)) {
          continue;
        }
        String key = settingKey(field, parentKey, classPrefix);
        collectHeader(field, parentKey, keys);
        if (!isOwnKey(key)) {
          continue;
        }
        keys.add(key + ".name");
        keys.add(key + ".description");
        if (Config.class.isAssignableFrom(field.getType())) {
          collectSettings(field.getType(), key, keys);
        } else {
          collectDropdownEntries(field, key, keys);
        }
      }
      for (Method method : type.getDeclaredMethods()) {
        if (!method.isAnnotationPresent(MethodOrder.class)) {
          continue;
        }
        String key = settingKey(method, parentKey, classPrefix);
        collectHeader(method, parentKey, keys);
        if (!isOwnKey(key)) {
          continue;
        }
        keys.add(key + ".name");
        keys.add(key + ".description");
        ButtonSetting button = method.getAnnotation(ButtonSetting.class);
        if (button != null && button.text().isEmpty() && button.translation().isEmpty()) {
          keys.add(key + ".text");
        }
      }
    }
  }

  private static <T extends Member & AnnotatedElement> String settingKey(
      T member, String parentKey, String classPrefix) {
    CustomTranslation custom = member.getAnnotation(CustomTranslation.class);
    String key = custom != null ? custom.value() : classPrefix;
    if (key == null) {
      return parentKey + "." + member.getName();
    }
    return key.endsWith(".") ? key + member.getName() : key;
  }

  private static String classTranslationPrefix(Class<?> configClass) {
    for (Class<?> type = configClass; type != null; type = type.getSuperclass()) {
      CustomTranslation custom = type.getAnnotation(CustomTranslation.class);
      if (custom != null) {
        return custom.value().endsWith(".") ? custom.value() : custom.value() + ".";
      }
    }
    return null;
  }

  private static void collectHeader(AnnotatedElement member, String parentKey, Set<String> keys) {
    SettingSection section = member.getAnnotation(SettingSection.class);
    if (section == null) {
      return;
    }
    String base = section.translation().isEmpty() ? parentKey : section.translation();
    String key = base + ".header." + section.value();
    if (isOwnKey(key)) {
      keys.add(key + ".name");
    }
  }

  private static void collectDropdownEntries(Field field, String key, Set<String> keys) {
    if (!field.isAnnotationPresent(DropdownSetting.class)
        || field.isAnnotationPresent(DropdownEntryTranslationPrefix.class)) {
      return;
    }
    if (!(field.getGenericType() instanceof ParameterizedType property)) {
      return;
    }
    Type valueType = property.getActualTypeArguments()[0];
    if (!(valueType instanceof Class<?> enumType) || !enumType.isEnum()) {
      return;
    }
    for (Object constant : enumType.getEnumConstants()) {
      keys.add(key + ".entries." + TextFormat.SNAKE_CASE.toLowerCamelCase(constant.toString()));
    }
  }

  private static boolean isOwnKey(String key) {
    return key.startsWith(NAMESPACE + ".");
  }

  private static Map<String, Class<?>> hudWidgets() {
    Path classes = mainClassesDirectory();
    ClassLoader loader = TranslationKeysTest.class.getClassLoader();
    Map<String, Class<?>> widgets = new TreeMap<>();
    List<String> withoutId = new ArrayList<>();
    try (Stream<Path> files = Files.walk(classes)) {
      for (Path file : (Iterable<Path>) files::iterator) {
        String relative = classes.relativize(file).toString().replace('\\', '/');
        if (!relative.endsWith(".class") || relative.contains("$")) {
          continue;
        }
        String className = relative.substring(0, relative.length() - ".class".length()).replace('/', '.');
        Class<?> type;
        try {
          type = Class.forName(className, false, loader);
        } catch (Throwable ignored) {
          continue;
        }
        if (!HudWidget.class.isAssignableFrom(type) || Modifier.isAbstract(type.getModifiers())) {
          continue;
        }
        List<String> ids = widgetIds(type);
        if (ids.isEmpty()) {
          withoutId.add(type.getName());
        }
        for (String id : ids) {
          widgets.put(id, type);
        }
      }
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
    if (!withoutId.isEmpty()) {
      fail("Hud widgets without a 'static final String ...ID = \"...\"' constant: " + withoutId);
    }
    return widgets;
  }

  private static List<String> widgetIds(Class<?> widgetClass) {
    Path source = mainSourcesDirectory().resolve(widgetClass.getName().replace('.', '/') + ".java");
    Matcher matcher = WIDGET_ID.matcher(read(source));
    List<String> ids = new ArrayList<>();
    while (matcher.find()) {
      ids.add(matcher.group(1));
    }
    return ids;
  }

  private static Class<?> widgetConfig(Class<?> widgetClass) {
    for (Class<?> type = widgetClass; type != null && type != Object.class; type = type.getSuperclass()) {
      if (type.getGenericSuperclass() instanceof ParameterizedType parameterized) {
        for (Type argument : parameterized.getActualTypeArguments()) {
          if (argument instanceof Class<?> config && HudWidgetConfig.class.isAssignableFrom(config)) {
            return config;
          }
        }
      }
    }
    throw new AssertionError("No config type found for " + widgetClass.getName());
  }

  private static Set<String> scanSourceKeys() {
    Set<String> keys = new TreeSet<>();
    try (Stream<Path> files = Files.walk(mainSourcesDirectory())) {
      for (Path file : (Iterable<Path>) files::iterator) {
        if (!file.toString().endsWith(".java")) {
          continue;
        }
        String source = read(file);
        Matcher namespaced = NAMESPACE_KEY.matcher(source);
        while (namespaced.find()) {
          keys.add(NAMESPACE + namespaced.group(1));
        }
        Matcher literal = LITERAL_KEY.matcher(source);
        while (literal.find()) {
          keys.add(literal.group(1));
        }
        Matcher constant = PREFIX_CONSTANT.matcher(source);
        while (constant.find()) {
          Matcher usage = Pattern.compile("\\b" + constant.group(1) + "\\s*\\+\\s*\"([A-Za-z0-9_.]*[A-Za-z0-9_])\"")
              .matcher(source);
          while (usage.find()) {
            keys.add(constant.group(2) + usage.group(1));
          }
        }
      }
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
    return keys;
  }

  /** Keys the code assembles at runtime, which the source scan cannot see. */
  private static Set<String> dynamicKeys() {
    Set<String> keys = new TreeSet<>();
    String root = NAMESPACE + ".";
    keys.add(root + "hudWidgetCategory." + NAMESPACE + ".name");
    keys.add(root + "hudWidgetCategory." + NAMESPACE + ".description");
    for (String symbol : List.of("decimal", "grouping", "thousand", "million", "billion", "trillion")) {
      keys.add(root + "hudWidget.money." + symbol);
    }
    keys.add(root + "hudWidget." + NicknameHudWidget.ID + ".defaultValue");
    for (String booster : List.of("break", "drops", "experience", "fly", "mob")) {
      keys.add(root + "hudWidget." + BoosterHudWidget.ID + "." + booster);
    }
    for (TransactionType type : TransactionType.values()) {
      keys.add(root + "notifications.payment." + type.name().toLowerCase(Locale.ROOT));
    }
    keys.add(root + "notifications.bank.deposit");
    keys.add(root + "notifications.bank.withdraw");
    keys.add(root + "notifications.remover.items");
    keys.add(root + "notifications.remover.mobs");
    for (String message : List.of("plotBordersOn", "plotBordersOff", "plotBordersUnavailable")) {
      keys.add(root + "messages." + message);
    }
    for (CloudRegionType type : CloudRegionType.values()) {
      keys.add(root + "region_type.with_name." + type.name().toLowerCase(Locale.ROOT));
    }
    for (Object tab : enumConstants("de.cosmohdx.griefergames.feature.wiki.WikiSite$Tab")) {
      keys.add(root + "wiki.tab." + ((Enum<?>) tab).name().toLowerCase(Locale.ROOT));
    }
    return keys;
  }

  private static Object[] enumConstants(String className) {
    try {
      return Class.forName(className).getEnumConstants();
    } catch (ClassNotFoundException exception) {
      throw new AssertionError(exception);
    }
  }

  private static void assertTranslated(String what, Collection<String> keys) {
    Map<String, List<String>> missing = new LinkedHashMap<>();
    for (String language : LANGUAGES) {
      Map<String, String> translations = translations(language);
      for (String key : keys) {
        if (!translations.containsKey(key)) {
          missing.computeIfAbsent(language, ignored -> new ArrayList<>()).add(key);
        }
      }
    }
    if (!missing.isEmpty()) {
      StringBuilder message = new StringBuilder(what).append(" without translation:");
      missing.forEach((language, languageKeys) -> {
        message.append("\n").append(language).append(" (").append(languageKeys.size()).append("):");
        languageKeys.forEach(key -> message.append("\n  ").append(key));
      });
      fail(message.toString());
    }
  }

  private static Map<String, String> translations(String language) {
    return TRANSLATIONS.computeIfAbsent(language, TranslationKeysTest::loadTranslations);
  }

  private static Map<String, String> loadTranslations(String language) {
    String path = "/assets/" + NAMESPACE + "/i18n/" + language + ".json";
    try (InputStream stream = TranslationKeysTest.class.getResourceAsStream(path)) {
      assertNotNull(stream, "Missing language file " + path);
      JsonObject root = JsonParser.parseReader(new InputStreamReader(stream, UTF_8)).getAsJsonObject();
      Map<String, String> flat = new TreeMap<>();
      for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
        flatten(flat, entry.getKey(), entry.getValue());
      }
      return flat;
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }

  /** Same rules as LabyMod: nested objects join with dots, blank values do not count. */
  private static void flatten(Map<String, String> target, String key, JsonElement element) {
    if (element.isJsonObject()) {
      for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
        flatten(target, key + "." + entry.getKey(), entry.getValue());
      }
    } else if (element.isJsonPrimitive() && !element.getAsString().isBlank()) {
      target.put(key, element.getAsString());
    }
  }

  private static Path mainClassesDirectory() {
    try {
      Path location = Path.of(GrieferGames.class.getProtectionDomain().getCodeSource().getLocation().toURI());
      if (!Files.isDirectory(location)) {
        throw new AssertionError("Main classes are not a directory: " + location);
      }
      return location;
    } catch (URISyntaxException exception) {
      throw new AssertionError(exception);
    }
  }

  private static Path mainSourcesDirectory() {
    for (Path candidate : List.of(Path.of("src/main/java"), Path.of("core/src/main/java"))) {
      if (Files.isDirectory(candidate)) {
        return candidate;
      }
    }
    throw new AssertionError("Main sources not found from " + Path.of("").toAbsolutePath());
  }

  private static String read(Path file) {
    try {
      return Files.readString(file, UTF_8);
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }
}
