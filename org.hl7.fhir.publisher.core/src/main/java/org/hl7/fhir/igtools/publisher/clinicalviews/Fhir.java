package org.hl7.fhir.igtools.publisher.clinicalviews;

import static org.hl7.fhir.igtools.publisher.clinicalviews.Py.*;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The module-level constants and functions of generate.py. */
final class Fhir {

  private Fhir() {
  }

  static final Set<String> ROOT_TECH = Set.of("meta", "implicitRules", "language", "text", "contained");
  static final Set<String> ANY_TECH = Set.of("id", "extension", "modifierExtension");
  static final Set<String> DOC_KEYS = Set.of("short", "definition", "comment", "requirements", "alias");
  static final Set<String> LEAF_TYPES = Set.of("Identifier", "CodeableConcept", "Coding", "Quantity", "SimpleQuantity", "Duration", "Age",
    "Distance", "Count", "Period", "Reference", "CodeableReference", "Ratio", "RatioRange", "Range", "Annotation", "ContactPoint", "Money",
    "Attachment", "Signature", "Extension", "Narrative");
  static final Map<String, String> TYPE_MAP = map("string", "text", "markdown", "text", "Annotation", "text", "uri", "text", "url", "text",
    "canonical", "text", "Attachment", "text", "ContactPoint", "text", "HumanName", "text", "Address", "text", "base64Binary", "text",
    "code", "coded", "Coding", "coded", "CodeableConcept", "coded", "Identifier", "id", "oid", "id", "uuid", "id", "id", "id",
    "Quantity", "quantity", "SimpleQuantity", "quantity", "Duration", "quantity", "Age", "quantity", "Distance", "quantity", "Count", "quantity",
    "Money", "quantity", "Range", "range", "integer", "count", "positiveInt", "count", "unsignedInt", "count", "integer64", "count",
    "decimal", "decimal", "Ratio", "ratio", "RatioRange", "ratio", "date", "date", "dateTime", "datetime", "instant", "datetime",
    "time", "time", "Period", "period", "boolean", "bool", "Reference", "link");
  static final Set<String> CONFORMANCE = Set.of("StructureDefinition", "ValueSet", "CodeSystem", "ConceptMap", "NamingSystem",
    "ImplementationGuide", "CapabilityStatement", "SearchParameter", "OperationDefinition", "StructureMap", "package", "expansions", "qa");
  static final Set<String> PRIMITIVES = Set.of("instant", "markdown", "canonical", "uri", "url", "string", "code", "id", "oid", "uuid", "base64Binary");
  static final List<String> DESCRIBE_KEYS = List.of("code", "vaccineCode", "recommendation.vaccineCode", "medication", "suppliedItem.item",
    "item.concept", "itemCodeableConcept", "substance.code", "administrableDoseForm", "event", "description", "relationship", "type", "class",
    "category", "diagnosis.condition", "instantiatesCanonical", "protocol", "productCode", "ingredient.item", "payor",
    "practitioner", "organization", "agent.who", "patient", "subject", "telecom");
  static final int WHAT_KEYS = 21;
  static final Set<String> CONTACT_SYSTEMS = Set.of("phone", "fax", "email", "pager", "url", "sms", "other");
  static final Set<String> ADDRESS_KEYS = Set.of("id", "extension", "use", "type", "text", "line", "city", "district", "state", "postalCode", "country", "period");
  static final Map<String, String> KIND_WORDS = map("link", "reference", "coded", "code", "text", "text", "date", "date", "datetime", "date and time",
    "quantity", "amount", "count", "number", "decimal", "number", "bool", "flag", "id", "identifier", "range", "range");
  static final Map<String, String> UNIT_WORDS = map("s", "second", "min", "minute", "h", "hour", "d", "day", "wk", "week", "mo", "month", "a", "year");
  static final Map<String, String> PART_BINDING = map("Coding", "code", "Ratio", "numerator.code", "Quantity", "code", "SimpleQuantity", "code",
    "Duration", "code", "Age", "code", "Distance", "code", "Count", "code", "Money", "currency");
  static final int MAX_VALUES = 12;
  // between example values of different repetitions, so that values holding commas stay apart
  static final String SEP = " \u00b7 ";
  static final int MAX_OPTIONS = 500;
  static final Map<String, String> SYSTEM_NAMES = map("http://loinc.org", "LOINC", "http://snomed.info/sct", "SNOMED CT", "http://unitsofmeasure.org", "UCUM",
    "http://hl7.org/fhir/sid/icd-10", "ICD-10", "http://hl7.org/fhir/sid/icd-10-cm", "ICD-10-CM", "http://hl7.org/fhir/sid/icd-9-cm", "ICD-9-CM",
    "http://www.whocc.no/atc", "ATC", "http://www.nlm.nih.gov/research/umls/rxnorm", "RxNorm", "http://hl7.org/fhir/sid/ndc", "NDC",
    "http://hl7.org/fhir/sid/cvx", "CVX", "http://www.ama-assn.org/go/cpt", "CPT", "http://dicom.nema.org/resources/ontology/DCM", "DICOM",
    "urn:iso:std:iso:3166", "ISO 3166", "urn:ietf:bcp:47", "BCP 47", "urn:iso:std:iso:11073:10101", "ISO/IEEE 11073", "http://www.orpha.net", "Orphanet");
  // short words a web address writes in lower case that stand for initials, as in icd-10-gm or local-drug-catalog
  static final Set<String> SLUG_WORDS = Set.of("a", "an", "and", "by", "for", "in", "of", "on", "or", "the", "to", "not", "per", "via", "cs", "vs", "cat",
    "day", "way", "use", "new", "old", "all", "end", "key", "age", "sex", "job", "law", "ear", "eye", "arm", "leg", "man", "son", "med", "lab");
  static final List<String> STRICT = List.of("required", "extensible", "preferred", "example");
  static final String CYRILLIC = "[\u0400-\u04ff]";
  static final Set<String> CYRILLIC_LANGS = Set.of("ru", "uk", "be", "bg", "sr", "mk", "kk", "ky", "tg", "mn");
  static final String TRANSLATION = "http://hl7.org/fhir/StructureDefinition/translation";
  // a template variable left unfilled when the package was made, such as {{title}} or ${DATE, T, D, -413}
  static final Pattern PLACEHOLDER = re("\\{\\{[^{}]*\\}\\}|\\$\\{[^{}]*\\}");
  static final String SNOMED = "http://snomed.info/sct";
  static final Pattern LOINC_NAME = re("^([^:]+):[^:]*:[^:]*:[^:]*:[^:]*(?::[^:]*)?$");
  static final Pattern SEMANTIC_TAG = re("\\s+\\(([^()\\d]+)\\)$");

  /**
   * Drops every text of a resource that holds an unfilled template variable, so that it reaches no reader, and a part left without its value
   * or with nothing, such as an identifier, extension or parameter whose value was one. True when v itself is to be dropped.
   */
  static boolean unfilled(Object v) {
    List<Object> dropped = new ArrayList<>();
    if (v instanceof Map) {
      Map<String, Object> m = M(v);
      List<String> keys = new ArrayList<>(m.keySet());
      for (int i = keys.size() - 1; i >= 0; i--) {
        Object x = m.get(keys.get(i));
        if (x instanceof String && PLACEHOLDER.matcher((String) x).find() || unfilled(x)) {
          m.remove(keys.get(i));
          dropped.add(keys.get(i));
        }
      }
      if (dropped.isEmpty()) {
        return false;
      }
      // an identifier without its value, an extension or parameter without its value[x]; a component keeps its code
      if (m.isEmpty() || dropped.contains("value")) {
        return true;
      }
      if (!Set.of("id", "url", "name").containsAll(m.keySet())) {
        return false;
      }
      for (Object k : dropped) {
        if (match("value[A-Z]", str(k)) != null) {
          return true;
        }
      }
      return false;
    }
    if (v instanceof List) {
      List<Object> l = L(v);
      for (int i = l.size() - 1; i >= 0; i--) {
        Object x = l.get(i);
        if (x instanceof String && PLACEHOLDER.matcher((String) x).find() || unfilled(x)) {
          l.remove(i);
        }
      }
    }
    return false;
  }

  /**
   * Drops the semantic tag, such as (procedure) or (bevinding), from SNOMED CT displays: readers want the term, not the fully specified name.
   * Concepts and designations inherit SNOMED CT from the system of the include or code system holding them.
   */
  static void untag(Object v, boolean snomed) {
    if (v instanceof List) {
      for (Object x : L(v)) {
        untag(x, snomed);
      }
    } else if (v instanceof Map) {
      Map<String, Object> m = M(v);
      boolean sct = snomed || str(or(m.get("system"), "")).startsWith(SNOMED);
      for (Map.Entry<String, Object> en : m.entrySet()) {
        String k = en.getKey();
        Object x = en.getValue();
        if (x instanceof String && sct && (k.equals("display") || k.equals("value")) && (k.equals("display") || m.containsKey("language") || m.containsKey("use"))) {
          Matcher t = SEMANTIC_TAG.matcher((String) x);
          if (t.find() && t.group(1).equals(lower(t.group(1))) && t.start() > 0) {
            en.setValue(((String) x).substring(0, t.start()));
          }
        } else if (x instanceof Map || x instanceof List) {
          untag(x, sct && (k.equals("concept") || k.equals("contains") || k.equals("designation")));
        }
      }
    }
  }

  /** What load() in generate.py does to a resource after parsing it: unfilled texts dropped, translated, SNOMED CT tags dropped. */
  static void prepare(Object r, String text) {
    if ((text == null || PLACEHOLDER.matcher(text).find()) && r instanceof Map && T(get(r, "resourceType"))) {
      unfilled(r);
    }
    if (!LANG.get().equals(DEFAULT_LANG.get()) && r instanceof Map && T(get(r, "resourceType"))
      && !sameLang(or(get(r, "language"), DEFAULT_LANG.get()), LANG.get())) {
      localise(r);
    }
    if (r instanceof Map && (text == null || text.contains("snomed.info/sct"))) {
      untag(r, eq(get(r, "resourceType"), "CodeSystem") && str(or(get(r, "url"), get(r, "supplements"), "")).startsWith(SNOMED));
    }
  }
  // the language the views are written in, and the guide's own language; resources are translated on load when they differ
  static final ThreadLocal<String> LANG = ThreadLocal.withInitial(() -> "en");
  static final ThreadLocal<String> DEFAULT_LANG = ThreadLocal.withInitial(() -> "en");
  static final List<String> PART_ORDER = List.of("type", "system", "code", "value", "contentType", "currency", "use");
  static final Map<String, List<String>> FIXED_PARTS = Map.of("Identifier", List.of("type", "use", "assigner.display", "assigner.reference",
    "assigner.identifier.value"), "ContactPoint", List.of("system", "use"), "Attachment", List.of("contentType"),
    "CodeableConcept", List.of("text"), "Money", List.of("currency"), "Ratio", List.of("numerator", "denominator"), "Reference", List.of("type"),
    "HumanName", List.of("use"), "Address", List.of("use", "type"));
  // the part that is the field's value, shown as 'Fixed: ...' when the profile fixes it
  static final Map<String, List<String>> VALUE_PARTS = Map.of("Identifier", List.of("value"), "ContactPoint", List.of("value"),
    "Annotation", List.of("text"), "Reference", List.of("display", "reference", "identifier.value"));
  static final Map<String, String> CODE_SYSTEMS = map("Identifier|use", "http://hl7.org/fhir/identifier-use",
    "ContactPoint|system", "http://hl7.org/fhir/contact-point-system", "ContactPoint|use", "http://hl7.org/fhir/contact-point-use",
    "HumanName|use", "http://hl7.org/fhir/name-use", "Address|use", "http://hl7.org/fhir/address-use",
    "Address|type", "http://hl7.org/fhir/address-type");
  // the template translates these words where they end a label, as it does TYPE_TEXT
  static final Map<String, String> TYPE_WORDS = map("dateTime", "date and time", "boolean", "yes / no", "CodeableConcept", "coded", "Coding", "coded",
    "string", "text", "markdown", "text", "Timing", "schedule", "integer", "number", "positiveInt", "number", "unsignedInt", "number",
    "integer64", "number", "decimal", "number", "Reference", "reference", "instant", "date and time", "canonical", "web address",
    "uri", "web address", "url", "web address", "Quantity", "quantity", "SimpleQuantity", "quantity");

  static Map<String, String> map(String... kv) {
    Map<String, String> m = new LinkedHashMap<>();
    for (int i = 0; i < kv.length; i += 2) {
      m.put(kv[i], kv[i + 1]);
    }
    return Collections.unmodifiableMap(m);
  }

  /** A hashable tuple, for Python's tuple keys and set members. */
  record K(Object a, Object b, Object c) {
    K(Object a, Object b) {
      this(a, b, null);
    }
  }

  static Object plain(Object md) {
    if (!(md instanceof String)) {
      return md;
    }
    String s = (String) md;
    // mathematical bold and italic letters, used as emphasis in plain text, as the letters they are
    s = sub("[\\x{1D400}-\\x{1D7FF}]", m -> java.text.Normalizer.normalize(m.group(), java.text.Normalizer.Form.NFKC), s);
    s = sub("!\\[[^\\]]*\\]\\([^)]*\\)", "", s);
    s = sub("\\[\\[([^\\]|]+?)\\s*(?:\\|[^\\]]*)?\\]\\]", m -> m.group(1), s);
    s = sub("\\[([^\\]]+)\\]\\([^)]*\\)", m -> m.group(1), s);
    s = sub("(?m)^\\s*\\[[^\\]]+\\]:\\s*\\S+.*$", "", s);
    s = sub("\\[([^\\]]+)\\]\\[[^\\]]*\\]", m -> m.group(1), s);
    s = sub("(?m)^\\s*\\|.*\\|\\s*$", "", s);
    s = sub("(\\*\\*|__)(.+?)\\1", m -> m.group(2), s);
    s = sub("(?<![\\w*\\\\])([*_])(?=[^\\s*_])([^*_\\n]*?[^\\s*_\\\\])\\1(?![\\w*])", m -> m.group(2), s);
    s = sub("`([^`]+)`", m -> m.group(1), s);
    s = sub("(?m)^(\\s*)[*+-]\\s+", m -> m.group(1) + "• ", s);
    s = sub("\\\\([\\\\`*_{}\\[\\]()#+.!|<>-])", m -> m.group(1), s);
    s = sub(re("</?(?:br|p|li|div|tr|td|th|h\\d|ul|ol|table|blockquote)\\b[^<>]*>", Pattern.CASE_INSENSITIVE), " ", s);
    s = sub(re("</?(?:a|abbr|b|code|em|i|mark|span|strong|sub|sup|u|small)\\b[^<>]*>", Pattern.CASE_INSENSITIVE), "", s);
    return unescape(sub("(?m)^#+\\s+", "", s));
  }

  static final Pattern ABBREVIATION = re("(?:\\b[A-Za-z]|(?:^|[\\s\"'(„“‘])\\d{1,2}|\\b(?:vs|cf|approx|incl|bzw|ca|nr|no|dr|ggf|evtl|bijv|bv|zgn|resp|eg|ie|abs|art|ziff|lit|bzgl|vgl|usw|inkl))$",
    Pattern.CASE_INSENSITIVE);
  static final Pattern LIST_ITEM = re("^(?:[*+•-]|\\d+[.)])\\s+");
  static final Set<String> PLACEHOLDER_TEXTS = Set.of("todo", "tbd", "tba", "to do", "to be done", "to be defined");
  static final Pattern LANG_TAG = re("^\\[([a-z]{2,3}(?:-[a-z]{2,4})?)\\]\\s*", Pattern.CASE_INSENSITIVE);
  static final Pattern FHIR_PATH = re("[A-Z][A-Za-z]+(?:\\.[a-z][A-Za-z]*(?:\\[x\\])?)+");

  /**
   * An element's text as read: plain, without the US Core USCDI marker; nothing for a bare element path, or a cross-version extension's
   * text about one, such as 'R5: Immunization.basedOn (new:Reference(...))'. tidy(text) in generate.py.
   */
  static String tidyText(Object text) {
    String t = sub("^(?:\\(USCDI\\)|ADDITIONAL USCDI:)\\s*", "", strip(str(plain(T(text) ? text : ""))));
    Matcher xver = match("R\\d[A-Z]?:\\s*", t);
    if (xver != null) {
      t = sub("\\s*\\(new\\)$", "", t.substring(xver.end()));
    }
    return FHIR_PATH.matcher(rstrip(t, ".")).matches() || xver != null && FHIR_PATH.matcher(t).lookingAt() ? "" : t;
  }

  static final Pattern CODE_LIST = re("^[\\w.-]+(?:\\s*\\|\\s*[\\w.-]+)+\\s*\\+?\\s*\\.?$");
  static final Pattern IDENTIFIER = re("^(?:[A-Za-z][a-z]+(?:[A-Z][a-z]+)+|\\S*\\[x\\])\\.?$");
  // base texts of every extension, also those SUSHI and Forge give a slice
  static final Set<String> GENERIC = Set.of("extension", "an extension", "optional extensions element", "optional extension element - found in all resources",
    "value of extension", "additional content defined by implementations", "extensions that cannot be ignored",
    "may be used to represent additional information that is not part of the basic definition of the element",
    "may be used to represent additional information that is not part of the basic definition of the resource",
    "value of extension - must be one of a constrained set of the data types (see extensibility for a list)",
    "value of extension - may be a resource or one of a constrained set of the data types (see extensibility in the spec for list)");
  static final Set<String> ANY_RESOURCE = Set.of("http://hl7.org/fhir/StructureDefinition/Resource", "http://hl7.org/fhir/StructureDefinition/DomainResource");
  static final Map<String, String> TYPE_TEXT = map("boolean", "yes / no", "string", "text", "markdown", "text", "code", "code", "Coding", "code",
    "CodeableConcept", "code", "integer", "number", "integer64", "number", "positiveInt", "number", "unsignedInt", "number", "decimal", "number",
    "date", "date", "dateTime", "date and time", "instant", "date and time", "time", "time", "Period", "period",
    "Quantity", "amount", "SimpleQuantity", "amount", "Count", "amount", "Distance", "amount", "Age", "age", "Duration", "duration",
    "Range", "range", "Ratio", "ratio", "RatioRange", "range", "Reference", "reference", "CodeableReference", "code or reference",
    "canonical", "web address", "uri", "web address", "url", "web address", "Identifier", "identifier", "id", "identifier",
    "oid", "identifier", "uuid", "identifier", "Attachment", "attachment", "base64Binary", "attachment", "Annotation", "note",
    "Timing", "schedule", "Signature", "signature", "HumanName", "name", "Address", "address", "ContactPoint", "contact details",
    "Money", "money", "SampledData", "measurement series", "Dosage", "dosage", "Expression", "expression");

  /** 'date and time or period' for the datatypes an element allows; an open choice of every datatype is 'any type'. */
  static String typeText(List<String> types) {
    if (types.size() > 20) {
      return "any type";
    }
    List<String> words = new ArrayList<>();
    for (String t : types) {
      words.addAll(split(TYPE_TEXT.containsKey(t) ? TYPE_TEXT.get(t) : lower(humanize(t)), " or "));
    }
    return String.join(" or ", dedupe(words));
  }

  static final Map<String, String> UCUM_ATOMS = map("Cel", "°C", "[degF]", "°F", "deg", "°", "[pi]", "π", "[in_i]", "in",
    "[ft_i]", "ft", "[lb_av]", "lb", "[oz_av]", "oz", "[iU]", "IU", "[IU]", "IU", "meq", "mEq", "ueq", "µEq", "eq", "Eq", "mo", "month",
    "wk", "week", "a", "year", "d", "day");

  /** str.translate(SUPERSCRIPT): digits and minus as superscripts. */
  static String superscript(String s) {
    String from = "0123456789-";
    String to = "⁰¹²³⁴⁵⁶⁷⁸⁹⁻";
    StringBuilder b = new StringBuilder();
    for (char c : s.toCharArray()) {
      int k = from.indexOf(c);
      b.append(k < 0 ? c : to.charAt(k));
    }
    return b.toString();
  }

  /**
   * A UCUM unit as read: mmHg for mm[Hg], °C for Cel, µg for ug, m² for m2, 10⁹/L for 10*9/L, L/day for L/d, annotations without braces,
   * nothing for the unit 1. A unit already written for people passes unchanged.
   */
  static String unitText(String unit) {
    if (strip(unit).equals("1")) {
      return "";
    }
    if (!search("[\\[*.]|\\b(?:Cel|meq|10\\d|[a-zA-Z]+\\d|u(?:g|L|l|mol|m|s|kat|IU|U|eq))\\b|^(?:d|wk|mo|a)$|/(?:d|a|wk|mo)\\b", unit)) {
      return strip(sub("\\{([^{}]*)\\}", m -> m.group(1), unit));
    }
    // annotations in braces are words, kept as written
    StringBuilder b = new StringBuilder();
    Matcher m = re("\\{[^{}]*\\}").matcher(unit);
    int at = 0;
    while (m.find()) {
      if (m.start() > at) {
        b.append(unitReadable(unit.substring(at, m.start())));
      }
      b.append(m.group(), 1, m.group().length() - 1);
      at = m.end();
    }
    if (at < unit.length()) {
      b.append(unitReadable(unit.substring(at)));
    }
    return strip(b.toString());
  }

  private static String unitAtom(Matcher m, String part) {
    String a = m.group();
    if (UCUM_ATOMS.containsKey(a)) {
      // day, week, month and year read as words alone or after a slash, as in L/day
      return !List.of("d", "wk", "mo", "a").contains(a) || strip(part).equals(a) || m.start() > 0 && part.charAt(m.start() - 1) == '/' ? UCUM_ATOMS.get(a) : a;
    }
    if (a.startsWith("[")) {
      return split(a.substring(1, a.length() - 1), "_").get(0);
    }
    // the UCUM prefix u is micro
    return fullmatch("u(?:g|L|l|mol|m|s|kat|IU|U|eq)", a) ? "µ" + a.substring(1) : a;
  }

  private static String unitReadable(String part) {
    String p = sub("\\[[^\\]]*\\]|[A-Za-z]+", m -> unitAtom(m, part), part);
    p = sub("10[*^](-?\\d+)", m -> "10" + superscript(m.group(1)), p);
    p = sub("(?<=[A-Za-zµ])(-?\\d+)\\b", m -> superscript(m.group(1)), p);
    return sub("(?<=[^\\d\\s])\\.(?=[^\\d\\s])", "·", p);
  }

  /** A name for a value set that is not in the guide or its packages, never its URI or OID: the words of its canonical, else the binding's own name or description, else 'Value set'. */
  static String vsName(String url, Map<String, Object> binding) {
    List<String> segs = split(rstrip(url, "/"), "/");
    String tail = segs.get(segs.size() - 1);
    Matcher answers = re("https?://loinc\\.org/vs/(LL\\d+-\\d)").matcher(url);
    if (answers.matches()) {
      return "LOINC answer list " + answers.group(1);
    }
    // a web page or an OID says nothing about the codes; the binding may
    boolean page = search("[.](?:html?|aspx?|php)\\b|[?#]", tail) || fullmatch("(?:urn:oid:)?[0-9.]+(?:--\\d+)?", tail);
    String words = page ? "" : addressWords(url, true);
    Object named = null;
    for (Object x : list(binding, "extension")) {
      if (x instanceof Map && eq(get(x, "url"), "http://hl7.org/fhir/StructureDefinition/elementdefinition-bindingName") && get(x, "valueString") instanceof String) {
        named = get(x, "valueString");
        break;
      }
    }
    String about = rstrip(str(plain(firstSentence(str(or(binding.get("description"), binding.get("documentation"), ""))))), ".");
    return T(words) ? words : T(named) ? humanize(str(named)) : 0 < len(about) && len(about) <= 120 ? about : "Value set";
  }

  /** A value set title with letters spelled out apart joined again, as HTTP Verb for 'H T T P Verb'. */
  static String tidyTitle(String title) {
    return sub("\\b[A-Z](?: [A-Z]\\b){2,}", m -> m.group().replace(" ", ""), strip(title));
  }

  /** A code system concept property's value as filter values write it, as 'true' or a code. */
  static String propertyText(Map<String, Object> prop) {
    for (Map.Entry<String, Object> en : prop.entrySet()) {
      if (en.getKey().startsWith("value")) {
        Object v = en.getValue() instanceof Map ? get(en.getValue(), "code") : en.getValue();
        return v instanceof Boolean ? lower(str(v)) : str(v);
      }
    }
    return null;
  }

  /** The allowed values of a coded element open to a whole code system. */
  static String anyCode(Object title) {
    return T(title) ? "Any code from " + str(title) : "Any code";
  }

  /** A URI with http and https, and a trailing slash, made alike for matching. */
  static String canonicalKey(Object url) {
    return sub("^https:", "http:", rstrip(strip(str(url)), "/"));
  }

  static String addressWords(String url) {
    return addressWords(url, false);
  }

  /**
   * The words of a code system's web address, as 'Local drug catalog' for http://fhir.example.org/cs/local-drug-catalog; '' for an OID or an
   * address without a readable last part. With version, a value set's trailing version number and ValueSet marker go, as 'Body site' for
   * .../ValueSet/body-site-1 or .../BodySiteVS.
   */
  static String addressWords(String url, boolean version) {
    if (fullmatch("(?:urn:oid:)?[0-9.]+", url) || match("https?://", url) == null) {
      return "";
    }
    List<String> segs = split(split(split(rstrip(url, "/"), "?").get(0), "#").get(0), "/");
    String tail = segs.get(segs.size() - 1);
    String[] hp = partition(url, "//");
    String host = hp[1].isEmpty() ? url : hp[2];
    if (!rstrip(host, "/").contains("/") || !search("[A-Za-z]{2}", tail) || fullmatch("[0-9.]+", tail)) {
      return "";
    }
    tail = sub("\\.\\w+$", "", tail);
    if (version) {
      tail = sub("(?<=[A-Za-z])[-_]\\d+$", "", tail);
      String t = sub("(?i)(?<=[a-z])[-_]?(?:vs|valueset)$|(?<=[a-z])VS$|(?<=_)VS_|^VS[-_]", "", tail);
      tail = T(t) ? t : tail;
    }
    List<String> words = new ArrayList<>();
    if (fullmatch("[a-z0-9_-]+", tail)) {
      for (String w : tail.split("[-_]+")) {
        if (!w.isEmpty()) {
          words.add(isAlpha(w) && len(w) <= 3 && !SLUG_WORDS.contains(w) ? upper(w) : w);
        }
      }
    } else {
      // a lower-case letter before capitals is part of the name, as in eHDSI or eReC
      for (String w : tail.split("[-_]+")) {
        if (match("[a-z][A-Z]{2}|[a-z][A-Z][a-z][A-Z]", w) != null) {
          words.add(w);
        } else {
          words.addAll(splitName(w));
        }
      }
    }
    return words.isEmpty() ? "" : cased(words);
  }

  static String textKey(Object text) {
    return String.join(" ", splitWs(sub("[\\W_]", " ", lower(str(plain(firstSentence(T(text) ? str(text) : "")))))));
  }

  static String plainS(Object md) {
    Object p = plain(md);
    return p == null ? null : p instanceof String ? (String) p : str(p);
  }

  /**
   * Whether a line goes on in the next one: the next goes on in lower case, or the line ends at a comma, a number or a short word such as 'zur';
   * not after the lead-in to a list.
   */
  static boolean wrapped(String line, String after) {
    return !after.isEmpty() && !line.endsWith(":") && !LIST_ITEM.matcher(after).lookingAt()
      && (match("[a-z0-9(]", after) != null || search("(?:[,;§]|(?:^|\\s)(?:[a-zäöüß]{1,3}|\\d+))$", line));
  }

  static String lstrip(String s) {
    int a = 0;
    while (a < s.length() && isSpace(s.codePointAt(a))) {
      a += Character.charCount(s.codePointAt(a));
    }
    return s.substring(a);
  }

  static String firstSentence(String text) {
    List<String> lines = new ArrayList<>();
    for (String x : re("\\r\\n?|\\n").split(strip(text == null ? "" : text), -1)) {
      lines.add(String.join(" ", splitWs(x)));
    }
    // the first line, with any lines it is hard-wrapped onto
    int end = lines.size();
    for (int k = 1; k < lines.size(); k++) {
      if (!wrapped(lines.get(k - 1), lines.get(k))) {
        end = k;
        break;
      }
    }
    String para = String.join("\n", lines.subList(0, end));
    Matcher m = re("[.!?](?=\\s|$)").matcher(para);
    while (m.find()) {
      String head = para.substring(0, m.end());
      String rest = para.substring(m.end());
      // not at e.g., z.B., a list number, inside brackets or quotes, or before a number such as Abs. 2; always at the end of a line
      if (rest.startsWith("\n") || !(m.group().equals(".") && ABBREVIATION.matcher(para.substring(0, m.start())).find() || count(head, "(") > count(head, ")")
        || count(head, "\"") % 2 != 0 || isDigit(lstripCp1(rest)))) {
        return head.replace("\n", " ");
      }
    }
    String line = para.replace("\n", " ");
    if (line.endsWith(":")) {
      // a lead-in to a list goes with the list
      List<String> items = new ArrayList<>();
      for (String x : lines.subList(end, lines.size())) {
        if (!x.isEmpty()) {
          items.add(LIST_ITEM.matcher(x).replaceAll(""));
        }
      }
      List<String> out = new ArrayList<>();
      out.add(line);
      for (int k = 0; k < items.size(); k++) {
        String x = items.get(k);
        out.add(k == items.size() - 1 || search("[.!?;:,]$", x) ? x : x + ";");
      }
      return String.join(" ", out);
    }
    return line;
  }

  /** rest.lstrip()[:1], by code point. */
  private static String lstripCp1(String rest) {
    String l = lstrip(rest);
    return l.isEmpty() ? "" : l.substring(0, Character.charCount(l.codePointAt(0)));
  }

  static final Map<String, String> ACRONYMS = map("id", "ID", "url", "URL", "uri", "URI", "uuid", "UUID", "oid", "OID", "fhir", "FHIR",
    "html", "HTML", "xhtml", "XHTML", "udi", "UDI", "etag", "ETag", "snomed", "SNOMED", "loinc", "LOINC", "icd", "ICD", "ucum", "UCUM");
  // abbreviations ids use for a word, as in preAuthRef or sectionProceduresHx
  static final Map<String, String> ABBREVIATIONS = map("auth", "authorization", "ref", "reference", "refs", "references", "desc", "description",
    "param", "parameter", "params", "parameters", "hx", "history", "lic", "license", "num", "number", "prac", "practitioner", "org", "organization",
    "hosp", "hospital", "loc", "location", "cat", "category", "mgmt", "management", "qty", "quantity", "dx", "diagnosis",
    "addr", "address", "msg", "message", "req", "request", "emp", "employee", "ctrl", "control", "cert", "certification",
    "img", "imaging", "enctr", "encounter", "doc", "document", "obs", "observation", "proc", "procedure");
  static final String LATIN = "0-9A-Za-zÀ-ɏ";
  static final Pattern GERMAN = re("[\u00e4\u00f6\u00fc\u00df\u00c4\u00d6\u00dc]|\\b(?:der|das|dem|und|oder|f\u00fcr|eines?|einer|nicht|wird|zur|zum|bei|mit|von|ist|im|auf|aller?)\\b"
    + "|\\w{3,}(?:ung|ungen|keit|heit|schaft)\\b");
  // words a slice name leaves out of the phrase it stands for, as in lieuDepart for 'Lieu de départ'
  static final Set<String> LINKS = Set.of("d", "l", "de", "du", "des", "la", "le", "da", "do", "dos", "das", "di", "del", "van", "der", "den",
    "von", "zu", "zur", "zum");

  /** Words of an id such as VSCat, memberID, e-mail or ergaenzende_Angaben, in their original case. */
  static List<String> splitName(String name) {
    name = sub("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z]{2})(?=[A-Z][a-z]{2})|(?<=[A-Za-z][a-z]{3})(?=[0-9]+(?:$|[^0-9A-Z]))|(?<=[0-9])(?=[a-z]{3})", " ",
      name.replace("[x]", ""));
    name = sub("\\b([A-Z]{2,})(?=[a-z]{4,}\\b)", m -> m.group(1) + " ", name);
    // a hyphen next to a single letter joins (E-mail, INS-C), any other one separates
    return splitWs(sub("(?<=[^\\W_]{2})-(?=[^\\W_]{2})|(?<=[^\\W_])-(?=[0-9])|(?<=[0-9])-(?=[^\\W_])|_", " ", name));
  }

  static String humanize(String name) {
    List<String> words = splitName(name);
    return words.isEmpty() ? name : cased(words);
  }

  static String cased(List<String> words) {
    List<String> out = new ArrayList<>();
    for (int i = 0; i < words.size(); i++) {
      String w = words.get(i);
      if (len(w) > 1 && isUpper(w) || upperCount(w) > 1) {
        // kept as written
      } else if (ACRONYMS.containsKey(lower(w))) {
        w = ACRONYMS.get(lower(w));
      } else if (ABBREVIATIONS.containsKey(lower(w))) {
        w = ABBREVIATIONS.get(lower(w));
        if (!out.isEmpty() && lower(out.get(out.size() - 1)).equals(w)) {
          continue;
        }
        w = i == 0 ? capitalize(w) : w;
      } else if (fullmatch("[A-Za-z]{1,3}[0-9]+", w) || len(w) > 2 && isAlpha(w) && !search("[aeiouyAEIOUY]", w)) {
        w = upper(w);
      } else {
        w = i == 0 ? capitalize(w) : lower(w);
      }
      out.add(w);
    }
    // a prefix written as a word of its own, as in preAuthRef
    return sub("\\b(Pre|pre) (?=[a-z]{3})", m -> m.group(1) + "-", String.join(" ", out));
  }

  static long upperCount(String w) {
    return w.codePoints().filter(Character::isUpperCase).count();
  }

  /** A word's letters and digits in lower case without accents, to match ids to text (ae for ä with umlauts). */
  static String fold(String w, boolean umlauts) {
    w = lower(w).replace("\u00df", "ss");
    if (umlauts) {
      w = w.replace("\u00e4", "ae").replace("\u00f6", "oe").replace("\u00fc", "ue");
    }
    return sub("[^0-9a-z]", "", java.text.Normalizer.normalize(w, java.text.Normalizer.Form.NFKD));
  }

  static String fold(String w) {
    return fold(w, false);
  }

  static boolean acronymPart(String w) {
    for (String p : split(w, "-")) {
      if (fullmatch("[A-Z][A-Z0-9]*", p)) {
        return true;
      }
    }
    return false;
  }

  static String acronyms(String label, Object text) {
    return acronyms(label, text, false);
  }

  /** Take the casing of acronyms such as ABO or ICD-10 from the element's short text; with spelling, also its accents and German nouns. */
  static String acronyms(String label, Object text, boolean spelling) {
    String tx = T(text) ? str(text) : "";
    Map<String, String> found = new HashMap<>();
    for (String t : findall("[" + LATIN + "]+(?:-[" + LATIN + "]+)*", tx)) {
      List<String> ws = new ArrayList<>();
      if (t.contains("-")) {
        if (acronymPart(t)) {
          ws.add(t);
        }
        ws.addAll(split(t, "-"));
      } else {
        ws.add(t);
      }
      for (String w : ws) {
        for (String k : List.of(fold(w), fold(w, true))) {
          if (!found.containsKey(k) || upperCount(found.get(k)) < 2 && upperCount(w) > upperCount(found.get(k))) {
            found.put(k, w);
          }
        }
      }
    }
    List<String> words = splitWs(label);
    List<String> out = new ArrayList<>();
    // German capitals only for a label all in the text's words, not an English one in a German guide
    boolean german = GERMAN.matcher(tx).find();
    for (String w : words.subList(Math.min(1, words.size()), words.size())) {
      if (isAlpha(w) && !found.containsKey(fold(w))) {
        german = false;
      }
    }
    while (!words.isEmpty()) {
      int n = 1;
      for (int c : new int[] {3, 2}) {
        if (words.size() >= c && words.subList(0, c).stream().allMatch(Py::isAlnum) && found.getOrDefault(fold(String.join("", words.subList(0, c))), "").contains("-")) {
          n = c;
          break;
        }
      }
      Matcher m = re("(\\W*)(.*?)(\\W*)").matcher(String.join(" ", words.subList(0, n)));
      m.matches();
      String lead = m.group(1);
      String seg = m.group(2);
      String tail = m.group(3);
      String t = found.get(fold(seg));
      if (!T(t) || len(seg) > 1 && isUpper(seg) && upperCount(t) < 2 || n == 1 && t.contains("-") && !acronymPart(t) || upperCount(t) < 2 && !spelling) {
        t = seg;
      } else if (upperCount(t) < 2) {
        t = german && isUpper(head(t, 1)) ? t : lower(t);
        t = out.isEmpty() || isUpper(head(seg, 1)) ? cap1(t) : t;
      }
      out.add(lead + t + tail);
      words = words.subList(n, words.size());
    }
    return String.join(" ", out);
  }

  /**
   * The part of a text that spells out an id's words, e.g. 'Member ID' for memberid or 'Lieu de départ' for lieuDepart. It can also take
   * abbreviations (prac lic for practitioner license) or initials (VS for Vital Signs).
   */
  static String spelled(List<String> words, String text, boolean abbrev, boolean initials) {
    String tx = text == null ? "" : text;
    List<int[]> spans = new ArrayList<>();
    Matcher m = re("[" + LATIN + "]+").matcher(tx);
    while (m.find()) {
      List<Integer> cuts = new ArrayList<>();
      cuts.add(0);
      Matcher x = re("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])").matcher(m.group());
      while (x.find()) {
        cuts.add(x.start());
      }
      cuts.add(m.group().length());
      for (int i = 0; i + 1 < cuts.size(); i++) {
        spans.add(new int[] {m.start() + cuts.get(i), m.start() + cuts.get(i + 1)});
      }
    }
    List<String> keys = new ArrayList<>();
    for (String w : words) {
      keys.add(fold(w));
    }
    for (boolean umlauts : new boolean[] {false, true}) {
      List<Object[]> pieces = new ArrayList<>();
      for (int[] sp : spans) {
        pieces.add(new Object[] {sp[0], sp[1], fold(tx.substring(sp[0], sp[1]), umlauts)});
      }
      String found = new SpelledIn(pieces, keys, tx, abbrev, initials).find();
      if (T(found)) {
        return found;
      }
    }
    return null;
  }

  private static final class SpelledIn {
    final List<Object[]> pieces;
    final List<String> keys;
    final String text;
    final boolean abbrev;
    final boolean initials;
    final String full;
    final List<Integer> ends;

    SpelledIn(List<Object[]> pieces, List<String> keys, String text, boolean abbrev, boolean initials) {
      this.pieces = pieces;
      this.keys = keys;
      this.text = text;
      this.abbrev = abbrev;
      this.initials = initials;
      this.full = String.join("", keys);
      Set<Integer> es = new java.util.TreeSet<>();
      int sum = 0;
      es.add(0);
      for (String k : keys) {
        sum += k.length();
        es.add(sum);
      }
      this.ends = new ArrayList<>(es);
    }

    String key(int j) {
      return (String) pieces.get(j)[2];
    }

    Integer go(int j, int i, int skips) {
      if (i == full.length()) {
        return j;
      }
      if (j == pieces.size()) {
        return null;
      }
      String k = key(j);
      // a word of the text may split a word of the id (memberid, Member ID) but not join two (carePlan, Careplan)
      if (!k.isEmpty() && full.startsWith(k, i) && ends.stream().noneMatch(b -> i < b && b < i + k.length())) {
        Integer found = go(j + 1, i + k.length(), skips);
        if (found != null && found != 0) {
          return found;
        }
      }
      int e = i;
      if (ends.contains(i)) {
        for (int x : ends) {
          if (x > i) {
            e = x;
            break;
          }
        }
      }
      if (abbrev && 2 <= e - i && e - i <= 4 && !ACRONYMS.containsKey(full.substring(i, e)) && k.length() >= e - i + 3 && k.startsWith(full.substring(i, e))) {
        Integer found = go(j + 1, e, skips);
        if (found != null && found != 0) {
          return found;
        }
      }
      if (initials && keys.size() == 1 && 2 <= e - i && e - i <= 5 && j + e - i <= pieces.size()) {
        boolean all = true;
        for (int t = 0; t < e - i; t++) {
          String pk = key(j + t);
          if (!head(pk, 1).equals(full.substring(i + t, i + t + 1)) || !isAlpha(pk)) {
            all = false;
            break;
          }
        }
        if (all) {
          Integer found = go(j + e - i, e, skips);
          if (found != null && found != 0) {
            return found;
          }
        }
      }
      if (i != 0 && skips < 2 && LINKS.contains(text.substring((int) pieces.get(j)[0], (int) pieces.get(j)[1]))) {
        return go(j + 1, i, skips + 1);
      }
      return null;
    }

    String find() {
      for (int j = 0; j < pieces.size(); j++) {
        Integer end = !full.isEmpty() ? go(j, 0, 0) : null;
        if (end != null && end != 0) {
          String s = text.substring((int) pieces.get(j)[0], (int) pieces.get(end - 1)[1]);
          if (fullmatch("(?:[" + LATIN + " -]|'(?=s\\b)|(?<=\\b[dl])')+", s)) {
            return s;
          }
        }
      }
      return null;
    }
  }

  /** Whether a folded word of an id shortens a word of the text (img for imaging, il for Israeli) or gives the initials of some (mrn). */
  static boolean abbreviates(String w, String text) {
    List<String> keys = new ArrayList<>();
    for (String x : findall("[" + LATIN + "]+", text)) {
      keys.add(fold(x));
    }
    StringBuilder rx = new StringBuilder();
    for (int i = 0; i < w.length(); i++) {
      rx.append(i > 0 ? ".*?" : "").append(Pattern.quote(w.substring(i, i + 1)));
    }
    Pattern p = re(rx + ".*");
    for (String k : keys) {
      if (k.length() > w.length() && head(w, 1).equals(head(k, 1)) && p.matcher(k).matches()) {
        return true;
      }
    }
    for (int i = 0; i < keys.size(); i++) {
      StringBuilder b = new StringBuilder();
      for (String k : keys.subList(i, Math.min(keys.size(), i + w.length()))) {
        b.append(head(k, 1));
      }
      if (b.toString().equals(w)) {
        return true;
      }
    }
    return false;
  }

  /** A label's letters in lower case, in any script, so that Care team and Careteam compare equal. */
  static String labelKey(String text) {
    return sub("[\\W_]", "", lower(text));
  }

  /** A short text or title as a label: no leading article or Extension word (The priority of a message, FR conclusion extension). */
  static String nameText(Object text) {
    String t = sub(re("^(?:the|an?|extension)\\s+|\\s+extension$", Pattern.CASE_INSENSITIVE), "", strip(str(plain(text))));
    return sentence(t, GERMAN.matcher(t).find());
  }

  /** A phrase from a short text or title as a label: in sentence case unless German, with ids in it (valueBoolean, face-to-face) split. */
  static String sentence(String text, boolean german) {
    List<String> words = new ArrayList<>();
    for (String t : split(text, " ")) {
      List<String> parts = t.contains("-") && !acronymPart(t) && !search("[0-9]", t) ? split(t, "-") : List.of(t);
      for (String w : parts) {
        if (fullmatch("[a-z]{3,}(?:[A-Z][a-z]+)+|[A-Z][a-z]{5,}(?:[A-Z][a-z]+)+", w) || List.of("datetime", "codeableconcept").contains(fold(w))) {
          words.addAll(splitName(w));
        } else {
          words.add(w);
        }
      }
    }
    if (!german) {
      for (int i = 1; i < words.size(); i++) {
        if (fullmatch("[A-Z][a-z]+", words.get(i))) {
          words.set(i, lower(words.get(i)));
        }
      }
    }
    List<String> out = new ArrayList<>();
    for (String w : words) {
      if (!w.isEmpty()) {
        out.add(ACRONYMS.getOrDefault(lower(w), w));
      }
    }
    return cap1(String.join(" ", out));
  }

  static String typeWord(String code) {
    return TYPE_WORDS.containsKey(code) ? TYPE_WORDS.get(code) : TYPE_TEXT.containsKey(code) ? TYPE_TEXT.get(code) : lower(humanize(code));
  }

  /** 'date and time' for a value[x] type slice such as deceased[x]:deceasedDateTime. */
  static String typeSliceWords(String last, Map<String, Object> e) {
    String[] p = partition(last, ":");
    String head = p[0];
    String name = p[2];
    List<Object> codes = new ArrayList<>();
    for (Map<String, Object> t : maps(e, "type")) {
      codes.add(t.get("code"));
    }
    if (head.endsWith("[x]") && codes.size() == 1 && codes.get(0) instanceof String) {
      String c = (String) codes.get(0);
      if (name.equals(head.substring(0, head.length() - 3) + cap1(c))) {
        return typeWord(c);
      }
    }
    return null;
  }

  /** 'Deceased (date and time)' for a value[x] type slice such as deceased[x]:deceasedDateTime. */
  static String typeSliceLabel(String last, Map<String, Object> e) {
    String words = typeSliceWords(last, e);
    return T(words) ? humanize(partition(last, ":")[0]) + " (" + words + ")" : null;
  }

  static String parentId(String eid) {
    String[] p = rpartition(eid, ".");
    String head = p[0];
    String last = p[2];
    if (last.contains(":")) {
      return !head.isEmpty() ? head + "." + split(last, ":").get(0) : split(last, ":").get(0);
    }
    return head;
  }

  static boolean isSlice(String eid) {
    return last(eid, ".").contains(":");
  }

  /** The one kind of field that holds every type of a choice, or None when they need different fields. */
  static String choiceKind(List<String> types, Object bound) {
    boolean coded = false;
    for (String t : types) {
      if ("coded".equals(TYPE_MAP.get(t))) {
        coded = true;
      }
    }
    // a coded concept has text of its own, so it takes plain text as well
    Set<String> kinds = new LinkedHashSet<>();
    for (String t : types) {
      if (!(coded && (t.equals("string") || t.equals("markdown")))) {
        kinds.add(TYPE_MAP.getOrDefault(t, "text"));
      }
    }
    if (kinds.equals(Set.of("count", "decimal"))) {
      return "decimal";
    }
    if (kinds.equals(Set.of("date", "datetime"))) {
      return "datetime";
    }
    if (kinds.equals(Set.of("coded", "link"))) {
      return T(bound) ? "coded" : "link";
    }
    return kinds.size() == 1 ? kinds.iterator().next() : null;
  }

  static boolean bindable(List<String> types) {
    for (String t : types) {
      if ("coded".equals(TYPE_MAP.get(t)) || "quantity".equals(TYPE_MAP.get(t)) || List.of("CodeableReference", "string", "uri").contains(t)) {
        return true;
      }
    }
    return false;
  }

  static boolean isTech(Map<String, Object> e) {
    String path = (String) e.get("path");
    List<String> segs = split(path, ".");
    String last = segs.get(segs.size() - 1);
    return !isSlice((String) e.get("id")) && (ANY_TECH.contains(last) || (ROOT_TECH.contains(last) && segs.size() - 1 == 1));
  }

  /** An element only systems use, with all its parts: the resource's id, meta, implicitRules, language, text, contained, and a Bundle entry's fullUrl. */
  static boolean isTechnical(Map<String, Object> e) {
    List<String> segs = split(str(e.get("path")), ".");
    return segs.size() > 1 && (ROOT_TECH.contains(segs.get(1)) || segs.size() == 2 && segs.get(1).equals("id")) || eq(e.get("path"), "Bundle.entry.fullUrl");
  }

  static boolean isTypeMarker(Map<String, Map<String, Object>> byId, String eid) {
    return eq(fixedValue(byId.get(eid + ".url")), "http://hl7.org/fhir/StructureDefinition/_datatype");
  }

  static String combine(String inner, String outer) {
    List<String> a = split(inner, "..");
    List<String> b = split(outer, "..");
    return (b.get(0).equals("0") ? "0" : a.get(0)) + ".." + (!b.get(1).equals("1") ? "*" : a.get(1));
  }

  static boolean contains(Object actual, Object pattern) {
    if (actual instanceof List) {
      for (Object a : L(actual)) {
        if (contains(a, pattern)) {
          return true;
        }
      }
      return false;
    }
    if (pattern instanceof Map) {
      if (!(actual instanceof Map)) {
        return false;
      }
      Map<String, Object> am = M(actual);
      for (Map.Entry<String, Object> en : M(pattern).entrySet()) {
        if (!am.containsKey(en.getKey())) {
          return false;
        }
        Object av = am.get(en.getKey());
        Object pv = en.getValue();
        if (pv instanceof List) {
          for (Object x : L(pv)) {
            if (!contains(av, x)) {
              return false;
            }
          }
        } else if (!contains(av, pv)) {
          return false;
        }
      }
      return true;
    }
    return eq(actual, pattern);
  }

  static Object ordinal(Object c) {
    for (Object x : list(c, "extension")) {
      if (x instanceof Map && (str(get(x, "url", "")).endsWith("ordinalValue") || str(get(x, "url", "")).endsWith("itemWeight"))
        && isNum(get(x, "valueDecimal"))) {
        return get(x, "valueDecimal");
      }
    }
    for (Object p : list(c, "property")) {
      if (p instanceof Map && in(get(p, "code"), List.of("itemWeight", "ordinalValue", "weight")) && isNum(get(p, "valueDecimal"))) {
        return get(p, "valueDecimal");
      }
    }
    return null;
  }

  static Object fixedValue(Object e) {
    if (e instanceof Map) {
      for (Map.Entry<String, Object> en : M(e).entrySet()) {
        if (en.getKey().startsWith("fixed") || en.getKey().startsWith("pattern")) {
          return en.getValue();
        }
      }
    }
    return null;
  }

  /** The values at a path inside a fixed or pattern value, through every repetition. */
  static List<Object> dig(Object v, List<String> segs) {
    List<Object> vals = listOf(v);
    for (String s : segs) {
      List<Object> nx = new ArrayList<>();
      for (Object y : vals) {
        for (Object x : y instanceof List ? L(y) : listOf(y)) {
          if (x instanceof Map && M(x).get(s) != null) {
            nx.add(M(x).get(s));
          }
        }
      }
      vals = nx;
    }
    List<Object> out = new ArrayList<>();
    for (Object y : vals) {
      for (Object x : y instanceof List ? L(y) : listOf(y)) {
        if (x != null) {
          out.add(x);
        }
      }
    }
    return out;
  }

  /** Values fixed for a part of element base: on the part itself or in a pattern on an element between. */
  static List<Object> partValues(Map<String, Map<String, Object>> els, String base, String rel) {
    List<String> segs = rel.isEmpty() ? List.of() : split(rel, ".");
    for (int i = segs.size(); i >= 0; i--) {
      List<String> at = new ArrayList<>();
      at.add(base);
      at.addAll(segs.subList(0, i));
      List<Object> v = dig(fixedValue(els.get(String.join(".", at))), segs.subList(i, segs.size()));
      if (!v.isEmpty()) {
        return v;
      }
    }
    return new ArrayList<>();
  }

  /** A fixed part without its code or identifier system, which shows on its own line; the UCUM unity unit '1' says nothing. */
  static Object noSystem(Object v) {
    if (v instanceof Map) {
      Map<String, Object> m = M(v);
      Map<String, Object> out = new LinkedHashMap<>();
      for (Map.Entry<String, Object> en : m.entrySet()) {
        if (en.getKey().equals("system") || (en.getKey().equals("code") && eq(en.getValue(), "1") && eq(m.get("system"), "http://unitsofmeasure.org"))) {
          continue;
        }
        Object x = noSystem(en.getValue());
        if (x != null && !(x instanceof Map && M(x).isEmpty())) {
          out.put(en.getKey(), x);
        }
      }
      return out;
    }
    return v;
  }

  static Map<String, Object> normalize(Map<String, Object> sd) {
    List<Map<String, Object>> all = new ArrayList<>(elements(sd, "snapshot"));
    all.addAll(elements(sd, "differential"));
    for (Map<String, Object> e : all) {
      if (maps(e, "type").stream().anyMatch(t -> !t.containsKey("code"))) {
        // a primitive's value element can have a type with only an extended _code (STU3)
        List<Object> typed = new ArrayList<>();
        for (Map<String, Object> t : maps(e, "type")) {
          if (t.containsKey("code")) {
            typed.add(t);
          }
        }
        if (typed.isEmpty()) {
          e.remove("type");
        } else {
          e.put("type", typed);
        }
      }
      for (Map<String, Object> t : maps(e, "type")) {
        for (String k : List.of("profile", "targetProfile")) {
          if (t.get(k) instanceof String) {
            t.put(k, listOf(t.get(k)));
          }
        }
      }
      Object b = e.get("binding");
      if (T(b) && b instanceof Map && !M(b).containsKey("valueSet")) {
        Object ref = or(get(or(get(b, "valueSetReference"), new LinkedHashMap<>()), "reference"), get(b, "valueSetUri"));
        if (T(ref)) {
          M(b).put("valueSet", ref);
        }
      }
    }
    foldOrphanSlices(sd);
    return sd;
  }

  private static String sliceChoice(String prefix, String seg, String eid, Map<String, Map<String, Object>> byId) {
    String[] p = partition(seg, ":");
    String name = p[0];
    String sl = p[2];
    List<String> stems = new ArrayList<>();
    for (int i = 1; i < name.length(); i++) {
      if (isUpper(name.substring(i, i + 1)) && isLower(name.substring(0, 1))) {
        stems.add(name.substring(0, i));
      }
    }
    if (sl.isEmpty() || stems.isEmpty()) {
      return seg;
    }
    Map<String, Object> el = byId.get(eid);
    List<Object> codes = new ArrayList<>();
    for (Map<String, Object> t : maps(el, "type")) {
      codes.add(get(t, "code", ""));
    }
    String cap = codes.size() == 1 ? cap1(str(codes.get(0))) : "";
    String typed = !cap.isEmpty() && name.endsWith(cap) ? name.substring(0, name.length() - cap.length()) : "";
    String path = last(str(get(el, "path", "")), ".");
    for (int j = stems.size() - 1; j >= 0; j--) {
      String stem = stems.get(j);
      String x = stem + "[x]";
      boolean hit = (stem.equals(typed) && !byId.containsKey(rpartition(eid, ":")[0])) || path.equals(x);
      if (!hit) {
        for (String i : byId.keySet()) {
          if (i.equals(prefix + "." + x) || i.startsWith(prefix + "." + x + ":") || i.startsWith(prefix + "." + x + ".")) {
            hit = true;
            break;
          }
        }
      }
      if (hit) {
        return x + ":" + sl;
      }
    }
    return seg;
  }

  private static List<String> rename(String eid, Map<String, Map<String, Object>> byId) {
    List<String> segs = split(eid, ".");
    List<String> out = new ArrayList<>();
    for (int i = 0; i < segs.size(); i++) {
      String seg = segs.get(i);
      out.add(seg.contains(":") ? sliceChoice(String.join(".", out), seg, String.join(".", segs.subList(0, i + 1)), byId) : seg);
    }
    return out;
  }

  private static String dotted(List<String> x, int i, String seg) {
    List<String> l = new ArrayList<>(x.subList(0, i));
    l.add(seg);
    return String.join(".", l);
  }

  private static List<String> fold(List<String> x, Set<String> orphan) {
    List<String> out = new ArrayList<>();
    for (int i = 0; i < x.size(); i++) {
      String seg = x.get(i);
      String head = split(seg, ":").get(0);
      out.add(seg.contains(":") && orphan.contains(dotted(x, i, head)) ? head : seg);
    }
    return out;
  }

  static void foldOrphanSlices(Map<String, Object> sd) {
    List<Map<String, Object>> els = new ArrayList<>();
    for (Map<String, Object> e : elements(sd, "snapshot")) {
      if (e.get("id") instanceof String) {
        els.add(e);
      }
    }
    Map<String, Map<String, Object>> byId = new LinkedHashMap<>();
    for (Map<String, Object> e : els) {
      byId.put((String) e.get("id"), e);
    }
    List<List<String>> first = new ArrayList<>();
    for (Map<String, Object> e : els) {
      first.add(rename((String) e.get("id"), byId));
    }
    Set<String> ids = new HashSet<>();
    for (List<String> x : first) {
      ids.add(String.join(".", x));
    }
    Map<String, Set<String>> slices = new LinkedHashMap<>();
    for (List<String> x : first) {
      for (int i = 0; i < x.size(); i++) {
        String seg = x.get(i);
        if (seg.contains(":")) {
          slices.computeIfAbsent(dotted(x, i, split(seg, ":").get(0)), k -> new HashSet<>()).add(split(seg, ":").get(1));
        }
      }
    }
    Set<String> orphan = new HashSet<>();
    for (Map.Entry<String, Set<String>> en : slices.entrySet()) {
      if (!ids.contains(en.getKey()) && en.getValue().size() == 1) {
        orphan.add(en.getKey());
      }
    }
    for (int k = 0; k < els.size(); k++) {
      List<String> y = fold(first.get(k), orphan);
      if (!y.get(y.size() - 1).contains(":")) {
        els.get(k).remove("sliceName");
      }
      els.get(k).put("id", String.join(".", y));
    }
    Set<String> fin = new HashSet<>();
    for (Map<String, Object> e : els) {
      fin.add((String) e.get("id"));
    }
    for (Map<String, Object> d : elements(sd, "differential")) {
      if (d.get("id") instanceof String) {
        List<String> x = fold(rename((String) d.get("id"), byId), orphan);
        List<String> out = new ArrayList<>();
        for (String seg : x) {
          if (!seg.contains(":") && !fin.contains(dotted(out, out.size(), seg)) && isLower(head(seg, 1))) {
            for (int i = seg.length() - 1; i > 0; i--) {
              if (!isUpper(seg.substring(i, i + 1))) {
                continue;
              }
              String stem = seg.substring(0, i);
              String alt = null;
              for (String a : List.of(stem + "[x]:" + seg, stem + "[x]")) {
                if (fin.contains(dotted(out, out.size(), a))) {
                  alt = a;
                  break;
                }
              }
              if (alt != null) {
                seg = alt;
                break;
              }
            }
          }
          out.add(seg);
        }
        d.put("id", String.join(".", out));
      }
    }
  }

  // ---------- after the Profile class in generate.py ----------

  static boolean sameLang(Object a, Object b) {
    return primary(a).equals(primary(b));
  }

  private static String primary(Object lang) {
    String s = lang instanceof String x && !x.isEmpty() ? x : "en";
    int i = s.indexOf('-');
    return (i < 0 ? s : s.substring(0, i)).toLowerCase(java.util.Locale.ROOT);
  }

  /** The text of a translation extension on a primitive's _field in the views' language: the exact tag first, then the bare language. */
  static String translation(Object v) {
    Map<String, String> found = new LinkedHashMap<>();
    if (v instanceof Map) {
      for (Object ext : list(v, "extension")) {
        if (ext instanceof Map && TRANSLATION.equals(get(ext, "url"))) {
          Map<Object, Object> parts = new HashMap<>();
          for (Object x : list(ext, "extension")) {
            if (x instanceof Map) {
              parts.put(get(x, "url"), x);
            }
          }
          Object code = get(parts.get("lang"), "valueCode");
          Object text = or(get(parts.get("content"), "valueString"), get(parts.get("content"), "valueMarkdown"));
          if (code instanceof String c && text instanceof String t && !t.strip().isEmpty()) {
            found.putIfAbsent(c.toLowerCase(java.util.Locale.ROOT), t);
          }
        }
      }
    }
    String exact = found.get(LANG.get().toLowerCase(java.util.Locale.ROOT));
    if (exact != null) {
      return exact;
    }
    for (Map.Entry<String, String> e : found.entrySet()) {
      if (sameLang(e.getKey(), LANG.get())) {
        return e.getValue();
      }
    }
    return null;
  }

  /** A concept's designation in the views' language. */
  static Object designated(Object c) {
    for (Object x : asList(get(c, "designation"))) {
      if (x instanceof Map && get(x, "language") instanceof String l && !l.isEmpty() && sameLang(l, LANG.get())
        && get(x, "value") instanceof String v && !v.isEmpty()) {
        return v;
      }
    }
    return null;
  }

  /** Puts the translations of a resource's text into the views' language in place of the text. */
  static void localise(Object v) {
    if (v instanceof List<?> l) {
      for (Object x : l) {
        localise(x);
      }
    } else if (v instanceof Map) {
      Map<String, Object> m = M(v);
      for (String k : new ArrayList<>(m.keySet())) {
        if (!k.startsWith("_") || !m.containsKey(k.substring(1))) {
          continue;
        }
        Object base = m.get(k.substring(1)), ext = m.get(k);
        if (base instanceof String b && translation(ext) != null) {
          String tr = translation(ext);
          m.put(k.substring(1), tr);
          // a translated short name of an element stands in for the English label made from its path
          if (k.equals("_short") && m.containsKey("path") && !m.containsKey("label") && !tr.equals(b) && tr.length() <= 60 && !tr.contains(" | ")) {
            m.put("label", tr);
          }
        } else if (base instanceof List && ext instanceof List<?> el) {
          List<Object> bl = L(base);
          for (int i = 0; i < Math.min(bl.size(), el.size()); i++) {
            if (bl.get(i) instanceof String && translation(el.get(i)) != null) {
              bl.set(i, translation(el.get(i)));
            }
          }
        }
      }
      for (Map.Entry<String, Object> e : m.entrySet()) {
        if (!e.getKey().startsWith("_")) {
          localise(e.getValue());
        }
      }
    }
  }

  /** Whether text is in Cyrillic while the views' language is not written in it. */
  static boolean foreignScript(String text) {
    return search(CYRILLIC, text) && !CYRILLIC_LANGS.contains(primary(LANG.get()));
  }

  /** Configuration with text given per language, {"en": "...", "sv": "..."}, reduced to the views' language. */
  static Object inLanguage(Object v, List<String> langs) {
    if (v instanceof List<?> l) {
      List<Object> out = new ArrayList<>();
      for (Object x : l) {
        out.add(inLanguage(x, langs));
      }
      return out;
    }
    if (v instanceof Map) {
      Map<String, Object> m = M(v);
      boolean perLang = !m.isEmpty();
      for (Map.Entry<String, Object> e : m.entrySet()) {
        if (!(e.getValue() instanceof String) || !(langs.contains(e.getKey()) || e.getKey().equals("en"))) {
          perLang = false;
        }
      }
      if (perLang) {
        if (T(m.get(LANG.get()))) {
          return m.get(LANG.get());
        }
        for (Map.Entry<String, Object> e : m.entrySet()) {
          if (sameLang(e.getKey(), LANG.get()) && T(e.getValue())) {
            return e.getValue();
          }
        }
        return T(m.get(langs.get(0))) ? m.get(langs.get(0)) : m.values().iterator().next();
      }
      Map<String, Object> out = new LinkedHashMap<>();
      for (Map.Entry<String, Object> e : m.entrySet()) {
        out.put(e.getKey(), inLanguage(e.getValue(), langs));
      }
      return out;
    }
    return v;
  }

  /** Display of a concept in the views' language: the base display when the resource is in it, else a designation in it. */
  static Object langDisplay(Object c, Object res) {
    if (!sameLang(or(get(res, "language"), "en"), LANG.get())) {
      Object d = designated(c);
      if (T(d)) {
        return d;
      }
    }
    return get(c, "display");
  }

  /** r[key], or its translation when the resource is written in another language than the views'. */
  static Object langText(Object r, String key) {
    String t = translation(get(r, "_" + key));
    return t != null ? t : get(r, key);
  }

  interface NodeFn {
    void apply(Map<String, Object> n);
  }

  static void walkLeaves(Map<String, Object> n, NodeFn f) {
    for (Map<String, Object> c : maps(n, "children")) {
      if (T(c.get("children"))) {
        walkLeaves(c, f);
      } else {
        f.apply(c);
      }
    }
  }

  static void walk(Map<String, Object> n, NodeFn f) {
    f.apply(n);
    for (Map<String, Object> c : maps(n, "children")) {
      walk(c, f);
    }
  }

  static List<Object> formValues(Map<String, Object> n) {
    if (n.containsKey("fx")) {
      return L(n.get("fx"));
    }
    if (T(n.get("exs"))) {
      return L(n.get("exs"));
    }
    return T(n.get("ex")) ? listOf(n.get("ex")) : new ArrayList<>();
  }

  static Set<String> references(Object v) {
    Set<String> out = new LinkedHashSet<>();
    if (v instanceof List) {
      for (Object x : L(v)) {
        out.addAll(references(x));
      }
    } else if (v instanceof Map) {
      if (get(v, "reference") instanceof String) {
        out.add(sub("/_history/[^/]+$", "", (String) get(v, "reference")));
      }
      for (Object x : M(v).values()) {
        out.addAll(references(x));
      }
    }
    return out;
  }

  static List<Map<String, Object>> addresses(Object v) {
    List<Map<String, Object>> out = new ArrayList<>();
    addresses(v, out);
    return out;
  }

  private static void addresses(Object v, List<Map<String, Object>> out) {
    if (v instanceof List) {
      for (Object x : L(v)) {
        addresses(x, out);
      }
    } else if (v instanceof Map) {
      if (has(v, "line") || has(v, "city") || has(v, "district")) {
        out.add(M(v));
      }
      for (Object x : M(v).values()) {
        if (x instanceof Map || x instanceof List) {
          addresses(x, out);
        }
      }
    }
  }

  static String ownDisplay(Map<String, Object> c, Object lang) {
    Object d = c.get("display");
    return d instanceof String && sameLang(or(lang, "en"), LANG.get()) && !foreignScript((String) d) ? (String) d : null;
  }

  static List<Map<String, Object>> allCodings(Object v) {
    List<Map<String, Object>> out = new ArrayList<>();
    allCodings(v, out);
    return out;
  }

  private static void allCodings(Object v, List<Map<String, Object>> out) {
    if (v instanceof List) {
      for (Object x : L(v)) {
        allCodings(x, out);
      }
    } else if (v instanceof Map) {
      if (get(v, "code") instanceof String && get(v, "system") instanceof String) {
        out.add(M(v));
      }
      for (Object x : M(v).values()) {
        if (x instanceof Map || x instanceof List) {
          allCodings(x, out);
        }
      }
    }
  }

  private static BigInteger digits(String x) {
    return isDigit(x) ? new BigInteger(x.codePoints().map(cp -> '0' + Character.digit(cp, 10)).collect(StringBuilder::new,
      StringBuilder::appendCodePoint, StringBuilder::append).toString()) : BigInteger.ZERO;
  }

  /** semver_key as a comparator: numeric parts, then a pre-release (5.3.0-ballot) before its release (5.3.0). */
  static int semverCompare(String a, String b) {
    String[] pa = partition(a, "-");
    String[] pb = partition(b, "-");
    List<String> ma = split(pa[0], ".");
    List<String> mb = split(pb[0], ".");
    for (int i = 0; i < Math.min(ma.size(), mb.size()); i++) {
      int c = digits(ma.get(i)).compareTo(digits(mb.get(i)));
      if (c != 0) {
        return c;
      }
    }
    if (ma.size() != mb.size()) {
      return Integer.compare(ma.size(), mb.size());
    }
    boolean ra = pa[2].isEmpty();
    boolean rb = pb[2].isEmpty();
    if (ra != rb) {
      return ra ? 1 : -1;
    }
    if (ra) {
      return 0;
    }
    List<String> xa = split(pa[2].replace("-", "."), ".");
    List<String> xb = split(pb[2].replace("-", "."), ".");
    for (int i = 0; i < Math.min(xa.size(), xb.size()); i++) {
      String x = xa.get(i);
      String y = xb.get(i);
      int kx = isDigit(x) ? 0 : 1;
      int ky = isDigit(y) ? 0 : 1;
      if (kx != ky) {
        return Integer.compare(kx, ky);
      }
      int c = kx == 0 ? digits(x).compareTo(digits(y)) : x.compareTo(y);
      if (c != 0) {
        return c;
      }
    }
    return Integer.compare(xa.size(), xb.size());
  }

  static boolean truncated(Object vs) {
    Object e = get(or(vs, new LinkedHashMap<>()), "expansion", new LinkedHashMap<>());
    boolean unclosed = false;
    for (Object x : list(e, "extension")) {
      if (str(get(x, "url", "")).endsWith("valueset-unclosed") && T(get(x, "valueBoolean"))) {
        unclosed = true;
        break;
      }
    }
    int n = flattenContains(list(e, "contains")).size();
    Object count = null;
    for (Object p : list(e, "parameter")) {
      if (eq(get(p, "name"), "count")) {
        count = get(p, "valueInteger");
        break;
      }
    }
    Object total = get(e, "total");
    return (unclosed && !eq(total, (long) n)) || num(or(total, 0L)) > n || (!T(total) && count != null && n >= num(count));
  }

  static List<Map<String, Object>> additionalBindings(Map<String, Object> binding) {
    List<Map<String, Object>> out = new ArrayList<>(maps(binding, "additional"));
    for (Object x : list(binding, "extension")) {
      String u = str(get(x, "url", ""));
      if (u.endsWith("/elementdefinition-maxValueSet") || u.endsWith("/elementdefinition-minValueSet")) {
        Object vs = or(get(x, "valueCanonical"), get(x, "valueUri"), get(or(get(x, "valueReference"), new LinkedHashMap<>()), "reference"));
        if (T(vs)) {
          out.add(dict("purpose", last(u, "-").contains("max") ? "maximum" : "minimum", "valueSet", vs));
        }
      } else if (u.equals("http://hl7.org/fhir/tools/StructureDefinition/additional-binding")) {
        Map<String, Object> a = new LinkedHashMap<>();
        for (Object p : list(x, "extension")) {
          Object k = get(p, "url");
          Object v = choice(M(p), "value");
          if (eq(k, "usage")) {
            ((List<Object>) a.computeIfAbsent("usage", z -> new ArrayList<>())).add(v);
          } else if (in(k, List.of("purpose", "valueSet", "documentation", "shortDoco", "any"))) {
            a.put((String) k, v);
          }
        }
        out.add(a);
      }
    }
    return out;
  }

  static Object choice(Map<String, Object> o, String key) {
    if (o.containsKey(key)) {
      return o.get(key);
    }
    for (Map.Entry<String, Object> en : o.entrySet()) {
      String k = en.getKey();
      if (k.startsWith(key) && isUpper(head(k.substring(key.length()), 1))) {
        return en.getValue();
      }
    }
    return null;
  }

  static List<Map<String, Object>> codingsIn(Object v) {
    List<Map<String, Object>> out = new ArrayList<>();
    codingsIn(v, out);
    return out;
  }

  private static void codingsIn(Object v, List<Map<String, Object>> out) {
    if (v instanceof List) {
      for (Object x : L(v)) {
        codingsIn(x, out);
      }
    } else if (v instanceof Map) {
      if (get(v, "code") instanceof String && get(v, "system") instanceof String) {
        out.add(M(v));
      }
      for (String k : List.of("coding", "concept", "valueCodeableConcept", "valueCoding", "code")) {
        Object x = get(v, k);
        if (x instanceof Map || x instanceof List) {
          codingsIn(x, out);
        }
      }
    }
  }

  static List<Map<String, Object>> flattenConcepts(Object cs) {
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> c : maps(cs)) {
      out.add(c);
      out.addAll(flattenConcepts(get(c, "concept", new ArrayList<>())));
    }
    return out;
  }

  static List<Map<String, Object>> flattenContains(Object cs) {
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> c : maps(cs)) {
      out.add(c);
      out.addAll(flattenContains(get(c, "contains", new ArrayList<>())));
    }
    return out;
  }

  static boolean unusable(Map<String, Object> c) {
    if (T(c.get("abstract")) || T(c.get("inactive"))) {
      return true;
    }
    // a property is named by its code or, in some code systems, by its URI such as http://hl7.org/fhir/concept-properties#status
    for (Object p : list(c, "property")) {
      if (!(p instanceof Map)) {
        continue;
      }
      String code = rpartition(str(or(get(p, "code"), "")), "#")[2];
      if (in(code, List.of("notSelectable", "abstract", "inactive")) && T(get(p, "valueBoolean"))) {
        return true;
      }
      if (eq(code, "deprecated") && T(or(get(p, "valueDateTime"), get(p, "valueBoolean")))) {
        return true;
      }
      if (eq(code, "status") && List.of("deprecated", "retired", "inactive").contains(lower(str(or(get(p, "valueCode"), get(p, "valueString"), ""))))) {
        return true;
      }
    }
    return false;
  }

  static List<Object> asListOf(Object v) {
    return v instanceof List ? L(v) : v == null ? new ArrayList<>() : listOf(v);
  }

  // ---------- fmt ----------

  static final Map<Object, Object> NO_CODES = Collections.emptyMap();

  private static String s(Object o) {
    return o == null ? null : o instanceof String ? (String) o : str(o);
  }

  private static String joinFmt(String sep, Iterable<?> xs, Map<Object, Object> codes) {
    List<String> parts = new ArrayList<>();
    for (Object x : xs) {
      String f = fmt(x, codes);
      if (T(f)) {
        parts.add(f);
      }
    }
    return String.join(sep, parts);
  }

  private static String joinTruthyObj(String sep, List<Object> xs) {
    List<String> parts = new ArrayList<>();
    for (Object x : xs) {
      if (T(x)) {
        parts.add(str(x));
      }
    }
    return String.join(sep, parts);
  }

  static String fmt(Object v) {
    return fmt(v, null);
  }

  static String fmt(Object v, Map<Object, Object> codes) {
    if (!T(codes)) {
      codes = NO_CODES;
    }
    if (v == null) {
      return "";
    }
    if (v instanceof Boolean) {
      return (Boolean) v ? "true" : "false";
    }
    if (v instanceof Number) {
      return str(v);
    }
    if (v instanceof String) {
      String sv = (String) v;
      if (match("^\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d", sv) != null) {
        return slice(sv, 0, 10) + " " + slice(sv, 11, 16);
      }
      if (match("^\\d\\d:\\d\\d:\\d\\d$", sv) != null) {
        return slice(sv, 0, 5);
      }
      if (sv.startsWith("<div")) {
        String text = strip(sub("\\s+", " ", unescape(sub("<[^>]+>", " ", sv))));
        return text.startsWith("Generated Narrative") ? "" : clip(text);
      }
      return T(codes.get(sv)) ? s(codes.get(sv)) : sv;
    }
    if (v instanceof List) {
      return joinFmt(", ", L(v), codes);
    }
    Map<String, Object> m = M(v);
    boolean anyValue = false;
    for (String k : m.keySet()) {
      if (k.startsWith("value")) {
        anyValue = true;
        break;
      }
    }
    if (m.containsKey("url") && (m.containsKey("extension") || anyValue)) {
      Object val = null;
      for (Map.Entry<String, Object> en : m.entrySet()) {
        if (en.getKey().startsWith("value")) {
          val = en.getValue();
          break;
        }
      }
      if (val != null) {
        return fmt(val, codes);
      }
      return joinFmt(", ", list(m, "extension"), codes);
    }
    if (m.containsKey("low") || m.containsKey("high")) {
      Object lo = or(m.get("low"), new LinkedHashMap<>());
      Object hi = or(m.get("high"), new LinkedHashMap<>());
      if (T(lo) && T(hi) && eq(or(get(lo, "unit"), get(lo, "code")), or(get(hi, "unit"), get(hi, "code")))) {
        return str(get(lo, "value", "")) + " - " + fmt(hi, codes);
      }
      if (T(lo) && T(hi)) {
        return or(fmt(lo, codes), "...") + " - " + or(fmt(hi, codes), "...");
      }
      return T(lo) ? "from " + fmt(lo, codes) : "up to " + fmt(hi, codes);
    }
    if (m.containsKey("repeat") || m.containsKey("event")) {
      return fmtTiming(m, codes);
    }
    if (m.containsKey("availableTime") || m.containsKey("notAvailableTime")) {
      List<String> out = new ArrayList<>();
      for (Object t : list(m, "availableTime")) {
        List<String> ends = new ArrayList<>();
        for (String k : List.of("availableStartTime", "availableEndTime")) {
          if (has(t, k)) {
            ends.add(fmt(get(t, k)));
          }
        }
        List<String> days = new ArrayList<>();
        for (Object d : list(t, "daysOfWeek")) {
          days.add((String) d);
        }
        out.add(joinTruthy(" ", List.of(String.join(", ", days), T(get(t, "allDay")) ? "all day" : String.join("-", ends))));
      }
      return String.join("; ", out);
    }
    if (m.containsKey("who") && m.containsKey("when")) {
      return joinTruthy(", ", Arrays.asList(fmt(m.get("type"), codes), fmt(m.get("who"), codes), fmt(m.get("when"))));
    }
    if (m.containsKey("currency") && m.containsKey("value")) {
      return str(m.get("value")) + " " + str(m.get("currency"));
    }
    if (m.get("type") instanceof String && m.containsKey("amount")) {
      Object t = codes.get(m.get("type"));
      return (T(t) ? str(t) : (String) m.get("type")) + ": " + fmt(m.get("amount"), codes);
    }
    if (m.containsKey("dimensions") && (m.containsKey("origin") || m.containsKey("data"))) {
      int n = splitWs(str(get(m, "data", ""))).size();
      String step = m.containsKey("period") ? str(m.get("period")) + " ms"
        : m.containsKey("interval") ? str(m.get("interval")) + " " + str(get(m, "intervalUnit", "ms")) : "";
      return joinTruthy(", ", List.of(n != 0 ? n + " samples" : "samples", !step.isEmpty() ? "every " + step : "",
        num(get(m, "dimensions", 1L)) > 1 ? str(m.get("dimensions")) + " channels" : ""));
    }
    if (m.get("language") instanceof String && (m.containsKey("expression") || m.containsKey("reference"))
      && Set.of("id", "extension", "description", "name", "language", "expression", "reference").containsAll(m.keySet())) {
      // an Expression: what it is for, else the expression itself, not its language
      return s(or(langText(m, "description"), m.get("expression"), m.get("name"), m.get("reference"), ""));
    }
    if (m.containsKey("contentType") || m.containsKey("data") || (m.containsKey("url") && (m.containsKey("title")
      || Set.of("url", "size", "hash", "creation", "language", "height", "width", "frames", "duration", "pages").containsAll(m.keySet())))) {
      return T(m.get("title")) ? s(m.get("title")) : attachmentText(m);
    }
    if (m.containsKey("telecom") && (m.containsKey("name") || m.containsKey("purpose") || m.containsKey("organization"))) {
      return joinTruthy(", ", Arrays.asList(or(fmt(m.get("name"), codes), fmt(m.get("purpose"), codes)), fmt(m.get("telecom"), codes)));
    }
    if (m.containsKey("concept") || (m.containsKey("reference") && m.get("reference") instanceof Map)) {
      return or(fmt(m.get("concept"), codes), fmt(m.get("reference"), codes));
    }
    Set<String> keys = new HashSet<>();
    for (String k : m.keySet()) {
      if (!k.startsWith("_") && !k.equals("id") && !k.equals("extension")) {
        keys.add(k);
      }
    }
    if (m.get("text") instanceof String && Set.of("text", "time", "authorReference", "authorString").containsAll(keys) && m.size() > 1) {
      // an Annotation: the note alone, as who wrote it and when are not part of what was written
      return s(langText(m, "text"));
    }
    boolean asNeeded = false;
    for (String k : m.keySet()) {
      if (k.startsWith("asNeeded")) {
        asNeeded = true;
        break;
      }
    }
    if (m.containsKey("coding") || (m.get("text") instanceof String && m.size() <= 2 && !asNeeded)) {
      if (T(m.get("text"))) {
        return s(langText(m, "text"));
      }
      Object c = null;
      for (Object x : list(m, "coding")) {
        if (codes.containsKey(get(x, "code"))) {
          c = x;
          break;
        }
      }
      if (c == null) {
        c = ((List<Object>) or(m.get("coding"), listOf(new LinkedHashMap<>()))).get(0);
      }
      return s(or(codes.get(get(c, "code")), get(c, "display"), get(c, "code", "")));
    }
    if (m.containsKey("code") && m.containsKey("system") && !m.containsKey("value")) {
      return s(or(codes.get(m.get("code")), m.get("display"), m.get("code")));
    }
    if (m.get("system") instanceof String && CONTACT_SYSTEMS.contains(m.get("system")) && !m.containsKey("code")) {
      return s(or(m.get("value"), joinTruthyObj(" ", Arrays.asList(m.get("use"), m.get("system")))));
    }
    if (m.get("code") instanceof Map && m.containsKey("value")) {
      return strip(fmt(m.get("code"), codes) + ": " + fmt(m.get("value"), codes), ": ");
    }
    if (m.containsKey("value") && (m.containsKey("unit") || m.get("code") instanceof String)) {
      String word = !T(m.get("unit")) && eq(m.get("system"), "http://unitsofmeasure.org") ? UNIT_WORDS.get(m.get("code")) : null;
      if (T(word)) {
        return str(get(m, "comparator", "")) + str(m.get("value")) + " " + word + (eq(m.get("value"), 1L) ? "" : "s");
      }
      return strip(str(get(m, "comparator", "")) + str(m.get("value")) + " " + unitText(str(or(m.get("unit"), m.get("code"), ""))));
    }
    if (m.containsKey("lowNumerator") || m.containsKey("highNumerator")) {
      String lo = fmt(m.get("lowNumerator"));
      String hi = fmt(m.get("highNumerator"));
      String n = T(lo) && T(hi) && partition(lo, " ")[2].equals(partition(hi, " ")[2]) ? partition(lo, " ")[0] + "-" + hi
        : T(lo) && T(hi) ? lo + "-" + hi : T(lo) ? lo + " or more" : "up to " + hi;
      String den = fmt(m.get("denominator"));
      return T(den) ? n + " / " + den : n;
    }
    if (m.containsKey("numerator")) {
      String den = fmt(m.get("denominator"));
      return T(den) ? fmt(m.get("numerator")) + " / " + den : fmt(m.get("numerator"));
    }
    if (m.containsKey("start") || m.containsKey("end")) {
      if (T(m.get("end"))) {
        return T(m.get("start")) ? fmt(m.get("start")) + " to " + fmt(m.get("end")) : "until " + fmt(m.get("end"));
      }
      return "since " + fmt(m.get("start"));
    }
    if (m.containsKey("value")) {
      return (m.get("comparator") instanceof String ? (String) m.get("comparator") : "") + fmt(m.get("value"));
    }
    if (m.containsKey("display") || m.containsKey("reference")) {
      return s(or(m.get("display"), get(m, "reference", "")));
    }
    if (m.containsKey("family") || m.containsKey("given")) {
      if (T(m.get("text"))) {
        return s(m.get("text"));
      }
      List<Object> parts = new ArrayList<>(list(m, "prefix"));
      parts.addAll(list(m, "given"));
      parts.add(get(m, "family", ""));
      parts.addAll(list(m, "suffix"));
      return joinTruthyObj(" ", parts);
    }
    boolean addr = false;
    for (String k : List.of("line", "city", "district", "postalCode")) {
      if (m.containsKey(k)) {
        addr = true;
      }
    }
    if (addr || (ADDRESS_KEYS.containsAll(m.keySet()) && (m.get("text") instanceof String || m.containsKey("country") || m.containsKey("state")))) {
      if (T(m.get("text"))) {
        return s(m.get("text"));
      }
      List<Object> parts = new ArrayList<>(list(m, "line"));
      for (String k : List.of("city", "district", "state", "postalCode", "country")) {
        if (m.get(k) instanceof String) {
          parts.add(or(codes.get(m.get(k)), m.get(k)));
        }
      }
      return joinTruthyObj(", ", parts);
    }
    if (m.containsKey("div")) {
      // a narrative the publisher generated only repeats the record's own data (fmt drops it); an authored one, as in a section, is content
      return eq(m.get("status"), "empty") ? "" : fmt(m.get("div"));
    }
    if (m.get("resourceType") instanceof String) {
      return m.get("id") instanceof String ? m.get("resourceType") + "/" + m.get("id") : (String) m.get("resourceType");
    }
    if (m.containsKey("doseAndRate") || asNeeded || (m.containsKey("timing") && (m.containsKey("route") || m.containsKey("sequence")))) {
      Map<String, Object> d = new LinkedHashMap<>();
      for (Map.Entry<String, Object> en : m.entrySet()) {
        String k = en.getKey();
        if (!k.equals("sequence") && !((k.equals("asNeeded") || k.equals("asNeededBoolean")) && Boolean.FALSE.equals(en.getValue()))) {
          d.put(k, en.getValue());
        }
      }
      for (String k : List.of("asNeeded", "asNeededBoolean")) {
        if (Boolean.TRUE.equals(d.get(k))) {
          d.put(k, "as needed");
        }
      }
      if (T(d.get("asNeededFor"))) {
        d.remove("asNeeded");
        d.put("asNeededFor", "as needed for " + joinFmt(" or ", asIterable(d.get("asNeededFor")), codes));
      }
      if (T(d.get("asNeededCodeableConcept"))) {
        d.put("asNeededCodeableConcept", "as needed for " + fmt(d.get("asNeededCodeableConcept"), codes));
      }
      if (T(d.get("doseAndRate"))) {
        List<Object> dr = new ArrayList<>();
        for (Object x : asIterable(d.get("doseAndRate"))) {
          List<String> ps = new ArrayList<>();
          for (Map.Entry<String, Object> en : M(x).entrySet()) {
            String k = en.getKey();
            if (k.startsWith("dose") || k.startsWith("rate")) {
              ps.add(T(get(x, "type")) ? fmt(en.getValue(), codes) + " (" + fmt(get(x, "type"), codes) + ")" : fmt(en.getValue(), codes));
            }
          }
          dr.add(joinTruthy(", ", ps));
        }
        d.put("doseAndRate", dr);
      }
      m = d;
    }
    List<String> parts = new ArrayList<>();
    for (Map.Entry<String, Object> en : m.entrySet()) {
      String k = en.getKey();
      if (List.of("id", "extension", "modifierExtension", "url", "resourceType").contains(k)) {
        continue;
      }
      Object x = en.getValue();
      parts.add(x instanceof Boolean ? humanize(sub("Boolean$", "", k)) + ": " + fmt(x) : fmt(x, codes));
    }
    return clip(joinTruthy(", ", parts));
  }

  /** base64.b64decode(data, validate=False): characters outside the alphabet dropped; null where Python raises. */
  static byte[] b64decode(String data) {
    StringBuilder b = new StringBuilder();
    for (char c : data.toCharArray()) {
      if (c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '+' || c == '/' || c == '=') {
        b.append(c);
      }
    }
    try {
      return java.util.Base64.getDecoder().decode(b.toString());
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  /** The text of an attachment holding text, else where it is, else its content type and size. */
  static String attachmentText(Map<String, Object> v) {
    String data = v.get("data") instanceof String ? (String) v.get("data") : "";
    String kind = v.get("contentType") instanceof String ? (String) v.get("contentType") : "";
    if (!data.isEmpty() && match("text/|application/(?:[\\w.+-]*[+/])?(?:json|xml|markdown)\\b", kind) != null) {
      byte[] raw = b64decode(data);
      String text = "";
      if (raw != null) {
        try {
          text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(raw)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
          text = "";
        }
      }
      if (!strip(text).isEmpty()) {
        return clip(strip(sub("\\s+", " ", text)));
      }
    }
    if (v.get("url") instanceof String && !((String) v.get("url")).startsWith("urn:")) {
      return (String) v.get("url");
    }
    long size = v.get("size") instanceof Long || v.get("size") instanceof Boolean ? (long) num(v.get("size")) : (long) len(data) * 3 / 4;
    return !kind.isEmpty() && size != 0 ? kind + " (" + dataSize(size) + ")" : kind;
  }

  static String dataSize(long n) {
    return n < 1024 ? n + " bytes" : (long) Math.rint(n / 1024.0) + " kB";
  }

  static String clip(String text) {
    return len(text) <= 200 ? text : rpartitionHead(slice(text, 0, 200)) + " ...";
  }

  /** Example values for the data table, saying when there are more than it lists; repetitions are set apart more than the parts of one. */
  static String listing(List<String> vals) {
    return listing(vals, SEP);
  }

  static String listing(List<String> vals, String sep) {
    return vals.size() <= 5 ? String.join(sep, vals) : String.join(sep, vals.subList(0, 4)) + sep + "...";
  }

  /** o without the list items whose ids are in drop, sharing what is left unchanged. */
  static Object prune(Object o, Set<Id> drop) {
    if (o instanceof Map) {
      Map<String, Object> m = M(o);
      Map<String, Object> out = new LinkedHashMap<>();
      boolean same = true;
      for (Map.Entry<String, Object> en : m.entrySet()) {
        Object v = prune(en.getValue(), drop);
        same &= v == en.getValue();
        out.put(en.getKey(), v);
      }
      return same ? o : out;
    }
    if (o instanceof List) {
      List<Object> l = L(o);
      List<Object> out = new ArrayList<>();
      for (Object v : l) {
        if (!drop.contains(new Id(v))) {
          out.add(prune(v, drop));
        }
      }
      boolean same = out.size() == l.size();
      for (int i = 0; same && i < out.size(); i++) {
        same = out.get(i) == l.get(i);
      }
      return same ? o : out;
    }
    return o;
  }

  /** What the form fills in for one repetition of a group: the values of each part, and the repetitions of a repeating group inside it. */
  static Map<String, Object> repValues(Map<String, Object> n) {
    Map<String, Object> out = new LinkedHashMap<>();
    repValues(n, out);
    return out;
  }

  private static void repValues(Map<String, Object> c, Map<String, Object> out) {
    for (Map<String, Object> x : maps(c, "children")) {
      if (T(x.get("children"))) {
        if (T(x.get("fill")) && T(x.get("path"))) {
          out.putIfAbsent(str(x.get("path")), x.get("fill"));
        } else {
          repValues(x, out);
        }
      } else if (T(x.get("path")) && T(formValues(x))) {
        out.putIfAbsent(str(x.get("path")), formValues(x));
      }
    }
  }

  /** How many different fields an example fills, leaving out narrative. */
  static long fields(Object r) {
    Set<String> out = new HashSet<>();
    fieldPaths(r, "", out);
    return out.size();
  }

  private static void fieldPaths(Object v, String at, Set<String> out) {
    if (v instanceof Map) {
      for (Map.Entry<String, Object> en : M(v).entrySet()) {
        if (!(en.getValue() instanceof Map && M(en.getValue()).containsKey("div"))) {
          fieldPaths(en.getValue(), at + "." + en.getKey(), out);
        }
      }
    } else if (v instanceof List) {
      for (Object x : L(v)) {
        fieldPaths(x, at, out);
      }
    } else {
      out.add(at);
    }
  }

  /**
   * A discriminator path's segments, keeping extension('url') and ofType(X) whole and dropping $this;
   * target.reference.resolve() (STU3) resolves the Reference itself, as target.resolve() does.
   */
  static List<String> discPath(String path) {
    List<String> segs = new ArrayList<>();
    for (String x : findall("(?:[^.(]|\\([^)]*\\))+", path)) {
      if (!x.equals("$this")) {
        segs.add(x);
      }
    }
    List<String> out = new ArrayList<>();
    for (int i = 0; i < segs.size(); i++) {
      if (!(segs.get(i).equals("reference") && i + 1 < segs.size() && segs.get(i + 1).equals("resolve()"))) {
        out.add(segs.get(i));
      }
    }
    return out;
  }

  /** The CodeableConcept a value is: itself, a CodeableReference's concept or an extension's value. */
  static Map<String, Object> conceptOf(Object v) {
    if (v instanceof Map && M(v).containsKey("url")) {
      v = get(v, "valueCodeableConcept");
    } else if (v instanceof Map && get(v, "concept") instanceof Map && !T(get(v, "reference"))) {
      v = get(v, "concept");
    }
    if (v instanceof Map && get(v, "coding") instanceof List) {
      for (String k : M(v).keySet()) {
        if (!k.startsWith("_") && !Set.of("coding", "text", "id", "extension").contains(k)) {
          return null;
        }
      }
      return M(v);
    }
    return null;
  }

  /** The values at one discriminator segment: a child, the extensions with a url, or the value itself for ofType(). */
  static List<Object> discStep(Map<String, Object> o, String key) {
    Matcher m = re("(\\w+)\\('([^']*)'\\)").matcher(key);
    if (m.matches()) {
      List<Object> out = new ArrayList<>();
      for (Object x : asList(o.get(m.group(1)))) {
        if (x instanceof Map && eq(get(x, "url"), m.group(2))) {
          out.add(x);
        }
      }
      return out;
    }
    return key.startsWith("ofType(") ? listOf(o) : asList(choice(o, key));
  }

  /** s.rsplit(' ', 1)[0]. */
  private static String rpartitionHead(String s) {
    int i = s.lastIndexOf(' ');
    return i < 0 ? s : s.substring(0, i);
  }

  private static List<Object> asIterable(Object v) {
    if (v instanceof List) {
      return L(v);
    }
    if (v instanceof Map) {
      return new ArrayList<>(M(v).keySet());
    }
    if (v instanceof String) {
      List<Object> l = new ArrayList<>();
      ((String) v).codePoints().forEach(cp -> l.add(new String(Character.toChars(cp))));
      return l;
    }
    return new ArrayList<>();
  }

  private static String fmtTiming(Map<String, Object> v, Map<Object, Object> codes) {
    Object r = or(v.get("repeat"), new LinkedHashMap<>());
    List<String> parts = new ArrayList<>();
    if (T(v.get("code"))) {
      parts.add(fmt(v.get("code"), codes));
    }
    if (has(r, "frequency") || has(r, "period")) {
      Object f = get(r, "frequency", 1L);
      Object per = get(r, "period", 1L);
      Object unitO = UNIT_WORDS.containsKey(get(r, "periodUnit")) ? UNIT_WORDS.get(get(r, "periodUnit")) : get(r, "periodUnit", "");
      String times;
      if (T(get(r, "frequencyMax")) && !eq(get(r, "frequencyMax"), f)) {
        times = str(f) + "-" + str(get(r, "frequencyMax")) + " times";
      } else {
        times = isNum(f) && num(f) == 1 ? "once" : isNum(f) && num(f) == 2 ? "twice" : str(f) + " times";
      }
      String every;
      if (!T(unitO)) {
        every = "";
      } else {
        String unit = str(unitO);
        if (T(get(r, "periodMax")) && !eq(get(r, "periodMax"), per)) {
          every = "every " + str(per) + "-" + str(get(r, "periodMax")) + " " + unit + "s";
        } else if (eq(per, 1L)) {
          every = (List.of("a", "e", "i", "o", "u", "h").contains(head(unit, 1)) ? "an" : "a") + " " + unit;
        } else {
          every = "every " + str(per) + " " + unit + "s";
        }
      }
      parts.add(strip(times + " " + every));
    }
    if (T(get(r, "duration"))) {
      Object unit = UNIT_WORDS.containsKey(get(r, "durationUnit")) ? UNIT_WORDS.get(get(r, "durationUnit")) : get(r, "durationUnit", "");
      parts.add(strip("for " + str(get(r, "duration")) + (T(get(r, "durationMax")) ? "-" + str(get(r, "durationMax")) : "") + " " + str(unit)
        + (eq(get(r, "duration"), 1L) && !T(get(r, "durationMax")) ? "" : "s")));
    }
    if (T(get(r, "count"))) {
      Object c = get(r, "count");
      parts.add(T(get(r, "countMax")) && !eq(get(r, "countMax"), c) ? str(c) + "-" + str(get(r, "countMax")) + " times in total"
        : eq(c, 1L) ? "once in total" : str(c) + " times in total");
    }
    if (T(get(r, "timeOfDay"))) {
      parts.add("at " + fmt(get(r, "timeOfDay"), codes));
    }
    if (T(get(r, "dayOfWeek"))) {
      List<String> days = new ArrayList<>();
      for (Object d : asIterable(get(r, "dayOfWeek"))) {
        days.add((String) d);
      }
      parts.add("on " + String.join(", ", days));
    }
    if (T(get(r, "when"))) {
      parts.add(fmt(get(r, "when"), codes));
    }
    Object b = or(get(r, "boundsDuration"), new LinkedHashMap<>());
    if (get(b, "value") != null && T(UNIT_WORDS.get(get(b, "code")))) {
      parts.add("for " + str(get(b, "value")) + " " + UNIT_WORDS.get(get(b, "code")) + (eq(get(b, "value"), 1L) ? "" : "s"));
    } else if (T(b)) {
      parts.add("for " + fmt(b, codes));
    }
    for (String k : List.of("boundsPeriod", "boundsRange")) {
      if (T(get(r, k))) {
        parts.add(fmt(get(r, k), codes));
      }
    }
    if (T(v.get("event"))) {
      parts.add(fmt(v.get("event"), codes));
    }
    return joinTruthy(", ", parts);
  }
}
