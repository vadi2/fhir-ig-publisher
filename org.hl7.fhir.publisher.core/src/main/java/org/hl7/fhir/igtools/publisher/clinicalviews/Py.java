package org.hl7.fhir.igtools.publisher.clinicalviews;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.hl7.fhir.utilities.json.model.JsonArray;
import org.hl7.fhir.utilities.json.model.JsonBoolean;
import org.hl7.fhir.utilities.json.model.JsonElement;
import org.hl7.fhir.utilities.json.model.JsonNull;
import org.hl7.fhir.utilities.json.model.JsonNumber;
import org.hl7.fhir.utilities.json.model.JsonObject;
import org.hl7.fhir.utilities.json.model.JsonProperty;
import org.hl7.fhir.utilities.json.model.JsonString;

/**
 * Python semantics over a plain JSON tree (LinkedHashMap, ArrayList, String, Long, BigInteger, Double, Boolean, null),
 * so the builder reads like the generate.py it was ported from.
 */
@SuppressWarnings("unchecked")
final class Py {

  private Py() {
  }

  /** Python's ValueError: a file that is not JSON, or not UTF-8. */
  static class ValueError extends RuntimeException {
    ValueError(String message, Throwable cause) {
      super(message, cause);
    }
  }

  /** id(o) as a dict key or set member. */
  record Id(Object o) {
    @Override
    public boolean equals(Object other) {
      return other instanceof Id && ((Id) other).o == o;
    }

    @Override
    public int hashCode() {
      return System.identityHashCode(o);
    }
  }

  // ---------- tree ----------

  static Object fromJson(JsonElement e) {
    if (e == null || e instanceof JsonNull) {
      return null;
    }
    if (e instanceof JsonObject) {
      Map<String, Object> m = new LinkedHashMap<>();
      for (JsonProperty p : ((JsonObject) e).getProperties()) {
        m.put(p.getName(), fromJson(p.getValue()));
      }
      return m;
    }
    if (e instanceof JsonArray) {
      List<Object> l = new ArrayList<>();
      for (JsonElement x : ((JsonArray) e).getItems()) {
        l.add(fromJson(x));
      }
      return l;
    }
    if (e instanceof JsonBoolean) {
      return ((JsonBoolean) e).isValue();
    }
    if (e instanceof JsonNumber) {
      return number(((JsonNumber) e).getValue());
    }
    if (e instanceof JsonString) {
      return ((JsonString) e).getValue();
    }
    return e.toString();
  }

  static Object number(String s) {
    if (s.contains(".") || s.contains("e") || s.contains("E")) {
      return Double.parseDouble(s);
    }
    BigInteger bi = new BigInteger(s);
    return bi.bitLength() < 64 ? (Object) bi.longValue() : bi;
  }

  static JsonElement toJson(Object o) {
    if (o == null) {
      return new JsonNull();
    }
    if (o instanceof Map) {
      JsonObject j = new JsonObject();
      for (Map.Entry<String, Object> en : ((Map<String, Object>) o).entrySet()) {
        j.add(en.getKey(), toJson(en.getValue()));
      }
      return j;
    }
    if (o instanceof List) {
      JsonArray a = new JsonArray();
      for (Object x : (List<Object>) o) {
        a.add(toJson(x));
      }
      return a;
    }
    if (o instanceof Boolean) {
      return new JsonBoolean((Boolean) o);
    }
    if (o instanceof Double) {
      return new JsonNumber(floatRepr((Double) o));
    }
    if (o instanceof Number) {
      return new JsonNumber(o.toString());
    }
    return new JsonString(o.toString());
  }

  static Object deepCopy(Object o) {
    if (o instanceof Map) {
      Map<String, Object> m = new LinkedHashMap<>();
      for (Map.Entry<String, Object> en : ((Map<String, Object>) o).entrySet()) {
        m.put(en.getKey(), deepCopy(en.getValue()));
      }
      return m;
    }
    if (o instanceof List) {
      List<Object> l = new ArrayList<>(((List<Object>) o).size());
      for (Object x : (List<Object>) o) {
        l.add(deepCopy(x));
      }
      return l;
    }
    return o;
  }

  // ---------- access ----------

  static Map<String, Object> M(Object o) {
    return o instanceof Map ? (Map<String, Object>) o : null;
  }

  static List<Object> L(Object o) {
    return o instanceof List ? (List<Object>) o : null;
  }

  static String S(Object o) {
    return o instanceof String ? (String) o : null;
  }

  static boolean isDict(Object o) {
    return o instanceof Map;
  }

  static boolean isList(Object o) {
    return o instanceof List;
  }

  static boolean isStr(Object o) {
    return o instanceof String;
  }

  /** isinstance(o, (int, float)), which a bool also passes. */
  static boolean isNum(Object o) {
    return o instanceof Number || o instanceof Boolean;
  }

  /** d.get(k) on a dict; None for anything else (where Python would have raised, the data is not FHIR). */
  /** A constant set that answers false for null, as a Python set does for None, in place of throwing. */
  static <T> java.util.Set<T> nullSafe(java.util.Set<T> s) {
    return java.util.Collections.unmodifiableSet(new java.util.LinkedHashSet<>(s));
  }

  /** A constant map that answers null for a null key, as a Python dict does for None, in place of throwing. */
  static <K0, V> Map<K0, V> nullSafe(Map<K0, V> m) {
    return java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(m));
  }

  static Object get(Object m, String k) {
    return m instanceof Map ? ((Map<String, Object>) m).get(k) : null;
  }

  /** d.get(k, default): the default only when the key is missing. */
  static Object get(Object m, String k, Object def) {
    if (!(m instanceof Map)) {
      return def;
    }
    Map<String, Object> mm = (Map<String, Object>) m;
    return mm.containsKey(k) ? mm.get(k) : def;
  }

  static String gets(Object m, String k) {
    return S(get(m, k));
  }

  static Map<String, Object> getm(Object m, String k) {
    return M(get(m, k));
  }

  static boolean has(Object m, String k) {
    return m instanceof Map && ((Map<String, Object>) m).containsKey(k);
  }

  /** d.get(k, []) iterated as a list. */
  static List<Object> list(Object m, String k) {
    Object v = get(m, k);
    return v instanceof List ? (List<Object>) v : new ArrayList<>();
  }

  /** The dicts of d.get(k, []). */
  static List<Map<String, Object>> maps(Object m, String k) {
    return maps(get(m, k));
  }

  static List<Map<String, Object>> maps(Object v) {
    List<Map<String, Object>> out = new ArrayList<>();
    if (v instanceof List) {
      for (Object x : (List<Object>) v) {
        if (x instanceof Map) {
          out.add((Map<String, Object>) x);
        }
      }
    }
    return out;
  }

  static List<Object> asList(Object v) {
    if (v instanceof List) {
      return (List<Object>) v;
    }
    List<Object> l = new ArrayList<>();
    if (v != null) {
      l.add(v);
    }
    return l;
  }

  /** d.get('snapshot', {}).get('element', []). */
  static List<Map<String, Object>> elements(Object sd, String which) {
    return maps(get(get(sd, which, new LinkedHashMap<>()), "element"));
  }

  static Map<String, Object> dict(Object... kv) {
    Map<String, Object> m = new LinkedHashMap<>();
    for (int i = 0; i < kv.length; i += 2) {
      m.put((String) kv[i], kv[i + 1]);
    }
    return m;
  }

  /** dict(base, **extra): a copy with the extra keys set. */
  static Map<String, Object> with(Map<String, Object> base, Object... kv) {
    Map<String, Object> m = new LinkedHashMap<>(base);
    for (int i = 0; i < kv.length; i += 2) {
      m.put((String) kv[i], kv[i + 1]);
    }
    return m;
  }

  static List<Object> listOf(Object... items) {
    return new ArrayList<>(Arrays.asList(items));
  }

  // ---------- truth and equality ----------

  static boolean T(Object o) {
    if (o == null) {
      return false;
    }
    if (o instanceof Boolean) {
      return (Boolean) o;
    }
    if (o instanceof Double) {
      return (Double) o != 0.0;
    }
    if (o instanceof Long) {
      return (Long) o != 0;
    }
    if (o instanceof BigInteger) {
      return ((BigInteger) o).signum() != 0;
    }
    if (o instanceof Number) {
      return ((Number) o).doubleValue() != 0;
    }
    if (o instanceof String) {
      return !((String) o).isEmpty();
    }
    if (o instanceof Collection) {
      return !((Collection<?>) o).isEmpty();
    }
    if (o instanceof Map) {
      return !((Map<?, ?>) o).isEmpty();
    }
    return true;
  }

  /** a or b or ...: the first truthy value, else the last. */
  @SafeVarargs
  static <T> T or(T... vals) {
    for (int i = 0; i < vals.length - 1; i++) {
      if (T(vals[i])) {
        return vals[i];
      }
    }
    return vals[vals.length - 1];
  }

  static double num(Object o) {
    if (o instanceof Boolean) {
      return (Boolean) o ? 1 : 0;
    }
    if (o instanceof Number) {
      return ((Number) o).doubleValue();
    }
    throw new ClassCastException("not a number: " + o);
  }

  /** e.get(k, def) as a number, for comparisons such as e.get('min', 0) >= 1. */
  static double num(Object m, String k, double def) {
    Object v = get(m, k, def);
    return v instanceof Number || v instanceof Boolean ? num(v) : def;
  }

  static boolean eq(Object a, Object b) {
    if (a == b) {
      return true;
    }
    if (a == null || b == null) {
      return false;
    }
    if (isNum(a) && isNum(b)) {
      if (a instanceof BigInteger || b instanceof BigInteger) {
        return new BigDecimal(a.toString().equals("true") ? "1" : a.toString().equals("false") ? "0" : a instanceof Double ? new BigDecimal((Double) a).toPlainString() : a.toString())
          .compareTo(new BigDecimal(b.toString().equals("true") ? "1" : b.toString().equals("false") ? "0" : b instanceof Double ? new BigDecimal((Double) b).toPlainString() : b.toString())) == 0;
      }
      return num(a) == num(b);
    }
    if (a instanceof String || b instanceof String) {
      return a.equals(b);
    }
    if (a instanceof List && b instanceof List) {
      List<Object> x = (List<Object>) a;
      List<Object> y = (List<Object>) b;
      if (x.size() != y.size()) {
        return false;
      }
      for (int i = 0; i < x.size(); i++) {
        if (!eq(x.get(i), y.get(i))) {
          return false;
        }
      }
      return true;
    }
    if (a instanceof Map && b instanceof Map) {
      Map<String, Object> x = (Map<String, Object>) a;
      Map<String, Object> y = (Map<String, Object>) b;
      if (x.size() != y.size()) {
        return false;
      }
      for (Map.Entry<String, Object> en : x.entrySet()) {
        if (!y.containsKey(en.getKey()) || !eq(en.getValue(), y.get(en.getKey()))) {
          return false;
        }
      }
      return true;
    }
    return a.equals(b);
  }

  static boolean in(Object x, Collection<?> c) {
    for (Object y : c) {
      if (eq(x, y)) {
        return true;
      }
    }
    return false;
  }

  // ---------- str ----------

  static String str(Object o) {
    if (o == null) {
      return "None";
    }
    if (o instanceof Boolean) {
      return (Boolean) o ? "True" : "False";
    }
    if (o instanceof Double) {
      return floatRepr((Double) o);
    }
    if (o instanceof String) {
      return (String) o;
    }
    return repr(o);
  }

  static String repr(Object o) {
    if (o instanceof String) {
      String s = (String) o;
      String q = s.contains("'") && !s.contains("\"") ? "\"" : "'";
      StringBuilder b = new StringBuilder(q);
      for (char c : s.toCharArray()) {
        if (c == '\\') {
          b.append("\\\\");
        } else if (String.valueOf(c).equals(q)) {
          b.append('\\').append(c);
        } else if (c == '\n') {
          b.append("\\n");
        } else if (c == '\r') {
          b.append("\\r");
        } else if (c == '\t') {
          b.append("\\t");
        } else {
          b.append(c);
        }
      }
      return b.append(q).toString();
    }
    if (o instanceof List) {
      StringBuilder b = new StringBuilder("[");
      boolean first = true;
      for (Object x : (List<Object>) o) {
        b.append(first ? "" : ", ").append(repr(x));
        first = false;
      }
      return b.append(']').toString();
    }
    if (o instanceof Map) {
      StringBuilder b = new StringBuilder("{");
      boolean first = true;
      for (Map.Entry<String, Object> en : ((Map<String, Object>) o).entrySet()) {
        b.append(first ? "" : ", ").append(repr(en.getKey())).append(": ").append(repr(en.getValue()));
        first = false;
      }
      return b.append('}').toString();
    }
    if (o == null || o instanceof Boolean || o instanceof Double) {
      return str(o);
    }
    return o.toString();
  }

  /** repr(float): the shortest round-tripping digits, fixed from 1e-4 up to 1e16, else scientific. */
  static String floatRepr(double d) {
    if (Double.isNaN(d)) {
      return "nan";
    }
    if (Double.isInfinite(d)) {
      return d > 0 ? "inf" : "-inf";
    }
    if (d == 0) {
      return 1 / d < 0 ? "-0.0" : "0.0";
    }
    BigDecimal bd = new BigDecimal(Double.toString(Math.abs(d))).stripTrailingZeros();
    String digits = bd.unscaledValue().toString();
    int exp = digits.length() - bd.scale() - 1;
    String sign = d < 0 ? "-" : "";
    if (exp >= -4 && exp < 16) {
      if (exp >= 0) {
        StringBuilder ip = new StringBuilder(digits.substring(0, Math.min(digits.length(), exp + 1)));
        while (ip.length() < exp + 1) {
          ip.append('0');
        }
        String frac = digits.length() > exp + 1 ? digits.substring(exp + 1) : "0";
        return sign + ip + "." + frac;
      }
      return sign + "0." + "0".repeat(-exp - 1) + digits;
    }
    String mant = digits.substring(0, 1) + (digits.length() > 1 ? "." + digits.substring(1) : "");
    return sign + mant + "e" + (exp < 0 ? "-" : "+") + (Math.abs(exp) < 10 ? "0" : "") + Math.abs(exp);
  }

  /** f"{x:g}". */
  static String fmtG(Object x) {
    double d = num(x);
    if (Double.isNaN(d)) {
      return "nan";
    }
    if (Double.isInfinite(d)) {
      return d > 0 ? "inf" : "-inf";
    }
    if (d == 0) {
      return 1 / d < 0 ? "-0" : "0";
    }
    int p = 6;
    BigDecimal r = new BigDecimal(d).round(new MathContext(p, RoundingMode.HALF_EVEN));
    int exp = r.precision() - r.scale() - 1;
    String out;
    if (exp >= -4 && exp < p) {
      out = r.setScale(Math.max(0, p - 1 - exp), RoundingMode.HALF_EVEN).abs().toPlainString();
      if (out.contains(".")) {
        out = out.replaceAll("0+$", "").replaceAll("\\.$", "");
      }
      return (d < 0 ? "-" : "") + out;
    }
    String digits = r.unscaledValue().abs().toString();
    String mant = digits.substring(0, 1) + (digits.length() > 1 ? "." + digits.substring(1) : "");
    if (mant.contains(".")) {
      mant = mant.replaceAll("0+$", "").replaceAll("\\.$", "");
    }
    return (d < 0 ? "-" : "") + mant + "e" + (exp < 0 ? "-" : "+") + (Math.abs(exp) < 10 ? "0" : "") + Math.abs(exp);
  }

  /** len(json.dumps(o, indent=2)) with the default ensure_ascii. */
  static int jsonDumpsLen(Object o) {
    StringBuilder b = new StringBuilder();
    dumps(o, b, 0);
    return b.length();
  }

  private static void dumps(Object o, StringBuilder b, int level) {
    if (o instanceof Map) {
      Map<String, Object> m = (Map<String, Object>) o;
      if (m.isEmpty()) {
        b.append("{}");
        return;
      }
      b.append('{');
      boolean first = true;
      for (Map.Entry<String, Object> en : m.entrySet()) {
        b.append(first ? "" : ",").append('\n').append("  ".repeat(level + 1));
        dumpString(en.getKey(), b);
        b.append(": ");
        dumps(en.getValue(), b, level + 1);
        first = false;
      }
      b.append('\n').append("  ".repeat(level)).append('}');
    } else if (o instanceof List) {
      List<Object> l = (List<Object>) o;
      if (l.isEmpty()) {
        b.append("[]");
        return;
      }
      b.append('[');
      boolean first = true;
      for (Object x : l) {
        b.append(first ? "" : ",").append('\n').append("  ".repeat(level + 1));
        dumps(x, b, level + 1);
        first = false;
      }
      b.append('\n').append("  ".repeat(level)).append(']');
    } else if (o instanceof String) {
      dumpString((String) o, b);
    } else if (o == null) {
      b.append("null");
    } else if (o instanceof Boolean) {
      b.append((Boolean) o ? "true" : "false");
    } else if (o instanceof Double) {
      double d = (Double) o;
      b.append(Double.isNaN(d) ? "NaN" : Double.isInfinite(d) ? (d > 0 ? "Infinity" : "-Infinity") : floatRepr(d));
    } else {
      b.append(o);
    }
  }

  private static void dumpString(String s, StringBuilder b) {
    b.append('"');
    for (char c : s.toCharArray()) {
      switch (c) {
        case '"': b.append("\\\""); break;
        case '\\': b.append("\\\\"); break;
        case '\n': b.append("\\n"); break;
        case '\r': b.append("\\r"); break;
        case '\t': b.append("\\t"); break;
        case '\b': b.append("\\b"); break;
        case '\f': b.append("\\f"); break;
        default:
          if (c < 0x20 || c > 0x7e) {
            b.append(String.format("\\u%04x", (int) c));
          } else {
            b.append(c);
          }
      }
    }
    b.append('"');
  }

  // ---------- strings ----------

  static String[] partition(String s, String sep) {
    int i = s.indexOf(sep);
    return i < 0 ? new String[] {s, "", ""} : new String[] {s.substring(0, i), sep, s.substring(i + sep.length())};
  }

  static String[] rpartition(String s, String sep) {
    int i = s.lastIndexOf(sep);
    return i < 0 ? new String[] {"", "", s} : new String[] {s.substring(0, i), sep, s.substring(i + sep.length())};
  }

  static String head(String s, String sep) {
    return partition(s, sep)[0];
  }

  /** s.rpartition(sep)[2]. */
  static String last(String s, String sep) {
    return rpartition(s, sep)[2];
  }

  /** s.split(sep)[i], or '' past the end (where Python would raise). */
  static String splitAt(String s, String sep, int i) {
    List<String> p = split(s, sep);
    return i < p.size() ? p.get(i) : (i == -1 ? p.get(p.size() - 1) : "");
  }

  /** s.split(sep): keeps empty parts. */
  static List<String> split(String s, String sep) {
    List<String> out = new ArrayList<>();
    int start = 0;
    while (true) {
      int i = s.indexOf(sep, start);
      if (i < 0) {
        out.add(s.substring(start));
        return out;
      }
      out.add(s.substring(start, i));
      start = i + sep.length();
    }
  }

  static boolean isSpace(int cp) {
    return Character.isWhitespace(cp) || Character.isSpaceChar(cp) || cp == 0x85;
  }

  /** s.split(): runs of whitespace, no empty parts. */
  /** str.count: non-overlapping occurrences of sub. */
  static int count(String s, String sub) {
    int n = 0;
    for (int i = s.indexOf(sub); i >= 0; i = s.indexOf(sub, i + sub.length())) {
      n++;
    }
    return n;
  }

  static List<String> splitWs(String s) {
    List<String> out = new ArrayList<>();
    int i = 0;
    int n = s.length();
    while (i < n) {
      while (i < n && isSpace(s.codePointAt(i))) {
        i += Character.charCount(s.codePointAt(i));
      }
      int start = i;
      while (i < n && !isSpace(s.codePointAt(i))) {
        i += Character.charCount(s.codePointAt(i));
      }
      if (i > start) {
        out.add(s.substring(start, i));
      }
    }
    return out;
  }

  static String strip(String s) {
    int a = 0;
    int b = s.length();
    while (a < b && isSpace(s.codePointAt(a))) {
      a += Character.charCount(s.codePointAt(a));
    }
    while (b > a && isSpace(s.codePointBefore(b))) {
      b -= Character.charCount(s.codePointBefore(b));
    }
    return s.substring(a, b);
  }

  static String rstrip(String s, String chars) {
    int b = s.length();
    while (b > 0 && chars.indexOf(s.charAt(b - 1)) >= 0) {
      b--;
    }
    return s.substring(0, b);
  }

  static String strip(String s, String chars) {
    int a = 0;
    int b = s.length();
    while (a < b && chars.indexOf(s.charAt(a)) >= 0) {
      a++;
    }
    while (b > a && chars.indexOf(s.charAt(b - 1)) >= 0) {
      b--;
    }
    return s.substring(a, b);
  }

  static String join(String sep, Iterable<String> parts) {
    return String.join(sep, parts);
  }

  /** sep.join(filter(None, parts)). */
  static String joinTruthy(String sep, Iterable<String> parts) {
    List<String> l = new ArrayList<>();
    for (String p : parts) {
      if (p != null && !p.isEmpty()) {
        l.add(p);
      }
    }
    return String.join(sep, l);
  }

  static int len(String s) {
    return s.codePointCount(0, s.length());
  }

  /** s[a:b] by code points. */
  static String slice(String s, int a, int b) {
    int n = len(s);
    a = Math.max(0, Math.min(a, n));
    b = Math.max(a, Math.min(b, n));
    return s.substring(s.offsetByCodePoints(0, a), s.offsetByCodePoints(0, b));
  }

  /** s[:n] by chars, for ASCII data such as versions and dates. */
  static String head(String s, int n) {
    return s.length() <= n ? s : s.substring(0, n);
  }

  static String from(String s, int n) {
    return s.length() <= n ? "" : s.substring(n);
  }

  static boolean upperAt(String s, int i) {
    return i >= 0 && i < s.length() && isUpper(s.substring(i, i + 1));
  }

  static boolean isUpper(String s) {
    boolean cased = false;
    for (int i = 0; i < s.length(); ) {
      int cp = s.codePointAt(i);
      if (Character.isLowerCase(cp) || Character.isTitleCase(cp)) {
        return false;
      }
      if (Character.isUpperCase(cp)) {
        cased = true;
      }
      i += Character.charCount(cp);
    }
    return cased;
  }

  static boolean isLower(String s) {
    boolean cased = false;
    for (int i = 0; i < s.length(); ) {
      int cp = s.codePointAt(i);
      if (Character.isUpperCase(cp) || Character.isTitleCase(cp)) {
        return false;
      }
      if (Character.isLowerCase(cp)) {
        cased = true;
      }
      i += Character.charCount(cp);
    }
    return cased;
  }

  static boolean isAlpha(String s) {
    if (s.isEmpty()) {
      return false;
    }
    return s.codePoints().allMatch(Character::isLetter);
  }

  static boolean isAlnum(String s) {
    if (s.isEmpty()) {
      return false;
    }
    return s.codePoints().allMatch(cp -> Character.isLetter(cp) || Character.getType(cp) == Character.DECIMAL_DIGIT_NUMBER
      || Character.getType(cp) == Character.LETTER_NUMBER || Character.getType(cp) == Character.OTHER_NUMBER);
  }

  static boolean isDigit(String s) {
    if (s.isEmpty()) {
      return false;
    }
    return s.codePoints().allMatch(Character::isDigit);
  }

  static String upper(String s) {
    return s.toUpperCase(java.util.Locale.ROOT);
  }

  /** str.casefold(), by full case mapping up and down. */
  static String casefold(String s) {
    return s.toUpperCase(java.util.Locale.ROOT).toLowerCase(java.util.Locale.ROOT);
  }

  static String lower(String s) {
    return s.toLowerCase(java.util.Locale.ROOT);
  }

  static String capitalize(String s) {
    if (s.isEmpty()) {
      return s;
    }
    int cp = s.codePointAt(0);
    return new String(Character.toChars(Character.toTitleCase(cp))) + lower(s.substring(Character.charCount(cp)));
  }

  /** s[:1].upper() + s[1:]. */
  static String cap1(String s) {
    return s.isEmpty() ? s : upper(s.substring(0, 1)) + s.substring(1);
  }

  // ---------- regex ----------

  private static final Map<String, Pattern> PATTERNS = new java.util.concurrent.ConcurrentHashMap<>();

  /** A Python re pattern: unicode \w \s \d, and only \n ends a line. */
  static Pattern re(String p) {
    return PATTERNS.computeIfAbsent(p, k -> Pattern.compile(k, Pattern.UNICODE_CHARACTER_CLASS | Pattern.UNIX_LINES));
  }

  static Pattern re(String p, int flags) {
    return PATTERNS.computeIfAbsent(flags + "/" + p, k -> Pattern.compile(p, Pattern.UNICODE_CHARACTER_CLASS | Pattern.UNIX_LINES | flags));
  }

  /** re.sub with a literal replacement. */
  static String sub(String p, String repl, String s) {
    return re(p).matcher(s).replaceAll(Matcher.quoteReplacement(repl));
  }

  static String sub(Pattern p, String repl, String s) {
    return p.matcher(s).replaceAll(Matcher.quoteReplacement(repl));
  }

  static String sub(String p, Function<Matcher, String> f, String s) {
    Matcher m = re(p).matcher(s);
    StringBuilder b = new StringBuilder();
    while (m.find()) {
      m.appendReplacement(b, Matcher.quoteReplacement(f.apply(m)));
    }
    m.appendTail(b);
    return b.toString();
  }

  /** re.match: anchored at the start. */
  static Matcher match(String p, String s) {
    Matcher m = re(p).matcher(s);
    return m.lookingAt() ? m : null;
  }

  static boolean search(String p, String s) {
    return re(p).matcher(s).find();
  }

  static boolean fullmatch(String p, String s) {
    return re(p).matcher(s).matches();
  }

  /** re.findall for patterns with at most one group: the group's text where there is one. */
  static List<String> findall(String p, String s) {
    List<String> out = new ArrayList<>();
    Matcher m = re(p).matcher(s);
    while (m.find()) {
      out.add(m.groupCount() == 1 ? m.group(1) : m.group());
    }
    return out;
  }

  // ---------- html ----------

  private static final Map<String, String> ENTITIES = new LinkedHashMap<>();

  static {
    String[] e = {"amp", "&", "lt", "<", "gt", ">", "quot", "\"", "apos", "'", "nbsp", " ", "copy", "©", "reg", "®",
      "trade", "™", "hellip", "…", "mdash", "\u2014", "ndash", "–", "lsquo", "‘", "rsquo", "’", "ldquo", "“",
      "rdquo", "”", "bull", "•", "middot", "·", "deg", "°", "plusmn", "±", "times", "×", "divide", "÷",
      "micro", "µ", "para", "¶", "sect", "§", "laquo", "«", "raquo", "»", "le", "≤", "ge", "≥", "ne", "≠",
      "rarr", "→", "larr", "←", "uarr", "↑", "darr", "↓", "harr", "↔", "euro", "€", "pound", "£",
      "yen", "¥", "cent", "¢", "shy", "­", "ensp", " ", "emsp", " ", "thinsp", " ", "zwnj", "‌",
      "zwj", "‍", "auml", "ä", "ouml", "ö", "uuml", "ü", "Auml", "Ä", "Ouml", "Ö", "Uuml", "Ü",
      "aring", "å", "Aring", "Å", "szlig", "ß", "eacute", "é", "egrave", "è", "agrave", "à", "aacute", "á",
      "ccedil", "ç", "ntilde", "ñ", "oslash", "ø", "Oslash", "Ø", "aelig", "æ", "AElig", "Æ", "sup2", "²",
      "sup3", "³", "frac12", "½", "frac14", "¼", "frac34", "¾", "alpha", "α", "beta", "β", "gamma", "γ",
      "delta", "δ", "mu", "μ", "ast", "*"};
    for (int i = 0; i < e.length; i += 2) {
      ENTITIES.put(e[i], e[i + 1]);
    }
  }

  /** html.unescape for the entities narrative uses. */
  static String unescape(String s) {
    if (s.indexOf('&') < 0) {
      return s;
    }
    return sub("&(#[0-9]+;?|#[xX][0-9a-fA-F]+;?|[A-Za-z][A-Za-z0-9]*;?)", m -> {
      String g = m.group(1);
      String body = g.endsWith(";") ? g.substring(0, g.length() - 1) : g;
      try {
        if (body.startsWith("#x") || body.startsWith("#X")) {
          return new String(Character.toChars(Integer.parseInt(body.substring(2), 16)));
        }
        if (body.startsWith("#")) {
          return new String(Character.toChars(Integer.parseInt(body.substring(1))));
        }
      } catch (IllegalArgumentException e) {
        return "�";
      }
      String v = ENTITIES.get(body);
      return v != null && (g.endsWith(";") || Arrays.asList("amp", "lt", "gt", "quot", "nbsp", "copy", "reg").contains(body)) ? v : m.group();
    }, s);
  }

  // ---------- collections ----------

  /** list(dict.fromkeys(items)). */
  static <T> List<T> dedupe(Iterable<T> items) {
    return new ArrayList<>(new LinkedHashSet<>(toList(items)));
  }

  static <T> List<T> toList(Iterable<T> items) {
    List<T> l = new ArrayList<>();
    for (T t : items) {
      l.add(t);
    }
    return l;
  }

  static <T> List<T> head(List<T> l, int n) {
    return new ArrayList<>(l.subList(0, Math.min(n, l.size())));
  }

  static <T> List<T> tail(List<T> l, int n) {
    return n >= l.size() ? new ArrayList<>() : new ArrayList<>(l.subList(n, l.size()));
  }
}
