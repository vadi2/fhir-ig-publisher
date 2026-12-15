package org.hl7.fhir.igtools.publisher.clinicalviews;

import static org.hl7.fhir.igtools.publisher.clinicalviews.Fhir.*;
import static org.hl7.fhir.igtools.publisher.clinicalviews.Py.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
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

import org.hl7.fhir.exceptions.FHIRException;
import org.hl7.fhir.utilities.json.parser.JsonParser;

/** The Build class of generate.py: the IG's resources, its packages, and lookups across them. */
@SuppressWarnings("unchecked")
final class Build {

  final Map<String, Object> NO_BUNDLE = Collections.unmodifiableMap(new LinkedHashMap<>());

  final Path out;
  final List<Path> packageDirs;
  final String prefix;
  final List<String> warnings;

  final Map<Object, Map<String, Object>> sds = new LinkedHashMap<>();
  final Map<Object, Map<String, Object>> byUrl = new LinkedHashMap<>();
  final Map<String, Object> sdCache = new HashMap<>();
  final Map<Object, Map<Object, Object>> csCache = new HashMap<>();
  final Map<Object, Integer> completeCache = new HashMap<>();
  final Map<Object, Set<Object>> langCache = new HashMap<>();
  final Map<Object, Object> reqfixedCache = new HashMap<>();
  final Map<K, Object[]> describeCache = new HashMap<>();
  final Map<List<String>, Set<String>> genericCache = new HashMap<>();
  final Map<Id, Object> copies = new HashMap<>();
  // every option of a value set too long to list in the page, by the name of the file the form loads them from; shared by a guide's languages
  Map<String, List<String>> codeLists = new HashMap<>();
  private final Set<Id> describing = new LinkedHashSet<>();

  final Map<String, Object> ig;
  final Map<String, Object> pkg;
  final Map<Object, Object> localVs = new LinkedHashMap<>();
  final Map<Object, Map<String, Object>> expansions = new LinkedHashMap<>();
  final Map<K, Object> known = new HashMap<>();
  final Map<K, Integer> knownRank = new HashMap<>();
  final Map<K, Object> seen = new HashMap<>();
  final Map<K, Object> seenOther = new HashMap<>();
  // the Type/id of the resources the IG lists, which hold a canonical URL several of the guide's resources share
  private final Set<String> listed = new HashSet<>();
  // the guide's ValueSet files whose canonical URL another one holds
  private final Set<String> lostVs = new HashSet<>();

  private Map<String, Path> pkgs;
  private Map<Path, Map<String, Path>> inPkg;
  private Map<String, List<Path>> pkgCopies;
  private Map<String, Path> own;
  private Path corePkg;
  private final List<Path> depPkgs = new ArrayList<>();
  private Map<String, Path> depExamples;
  private Map<String, List<Object[]>> identified;
  private final Map<Path, Object[]> internals = new HashMap<>();

  private final Map<Id, String> refOf = new HashMap<>();
  private final Map<String, Map<String, Object>> claimed = new HashMap<>();
  private Map<String, Object[]> examples;
  private Map<String, List<Object[]>> claims;
  private Map<String, Map<String, Object>> bundled;
  private Map<String, List<Object[]>> bundleOf;
  private Map<String, String> bundlePage;
  private Map<Id, String> fullPage;

  private Map<Object, String> canon;
  private Map<Object, Path> localCs;
  private Map<K, Object> vsConcepts;
  private Set<String> idPrefixes;
  private Map<String, List<Map<String, Object>>> supplements;
  private Map<String, Object> addressVs;
  private Set<K> coreKeys;
  private final Map<String, Set<K>> releaseKeys = new HashMap<>();

  private final Map<Path, Object> parsed = new HashMap<>();
  final Map<String, Map<Object, Map<String, Object>>> coreEls = new HashMap<>();
  final Set<String> missing = new HashSet<>(); // extension definitions not found, warned about once
  private Map<String, String> brands;
  private Map<String, String> typeNames;
  private Map<String, String> acronymCase;
  private Map<String, Object> naming;
  private Map<Object, String> sliceNames;
  private final Map<List<Object>, Path> releases = new HashMap<>();
  private Map<K, Object> more;
  private Map<String, Set<Object>> bareVs;

  Build(Path out, String prefix, List<Path> packageDirs, Map<String, Object> manifest, Map<String, Object> expansionBundle, List<String> warnings) {
    this.out = out;
    this.prefix = prefix == null ? "" : prefix;
    this.packageDirs = packageDirs;
    this.warnings = warnings;
    List<Map<String, Object>> igs = new ArrayList<>();
    for (Path f : glob(out, "ImplementationGuide-*.json")) {
      igs.add(M(load(f)));
    }
    this.pkg = manifest == null ? new LinkedHashMap<>() : manifest;
    String name = str(or(pkg.get("name"), ""));
    String base = sub("\\.r\\d+b?$", "", name);
    String canon = rstrip(str(or(pkg.get("canonical"), "")), "/");
    List<Map<String, Object>> mine = new ArrayList<>();
    for (Map<String, Object> g : igs) {
      if (eq(get(g, "packageId"), name)) {
        mine.add(g);
      }
    }
    if (mine.isEmpty()) {
      for (Map<String, Object> g : igs) {
        if (!base.isEmpty() && str(get(g, "packageId", "")).startsWith(base)) {
          mine.add(g);
        }
      }
    }
    if (mine.isEmpty()) {
      for (Map<String, Object> g : igs) {
        if (!canon.isEmpty() && str(get(g, "url", "")).startsWith(canon + "/")) {
          mine.add(g);
        }
      }
    }
    if (mine.isEmpty()) {
      // one IG published under another package name is still the guide's own, unless its canonical says otherwise
      for (Map<String, Object> g : igs) {
        if (!T(pkg) || (igs.size() == 1 && (!has(g, "packageId") || canon.isEmpty()))) {
          mine.add(g);
        }
      }
    }
    this.ig = mine.isEmpty() || mine.get(0) == null ? new LinkedHashMap<>() : mine.get(0);
    List<Object> igRes = new ArrayList<>(list(get(ig, "definition", new LinkedHashMap<>()), "resource"));
    for (Object pk : list(ig, "package")) {
      igRes.addAll(list(pk, "resource"));
    }
    for (Object res : igRes) {
      if (res instanceof Map) {
        Object ref = get(or(get(res, "reference"), get(res, "sourceReference"), new LinkedHashMap<>()), "reference");
        if (T(ref)) {
          List<String> segs = split(str(ref), "/");
          listed.add(String.join("/", segs.subList(Math.max(0, segs.size() - 2), segs.size())));
        }
      }
    }
    for (Path f : glob(out, "StructureDefinition-*.json")) {
      Map<String, Object> sd = M(load(f));
      if (sd == null || !eq(sd.get("resourceType"), "StructureDefinition")) {
        continue;
      }
      normalize(sd, this::warn);
      boolean noIds = false;
      for (Map<String, Object> e : elements(sd, "snapshot")) {
        if (!e.containsKey("id")) {
          noIds = true;
        }
      }
      if (noIds) {
        warn("skipped " + f.getFileName() + ": its elements have no ids (FHIR DSTU2 or older)");
        continue;
      }
      sds.put(sd.get("id"), sd);
      if (canonWins(sd, byUrl.get(sd.get("url")))) {
        byUrl.put(sd.get("url"), sd);
      }
    }
    Map<Object, Object[]> held = new HashMap<>();
    for (Path f : glob(out, "ValueSet-*.json")) {
      Map<String, Object> vs = M(load(f));
      Object url = vs.get("url");
      if (canonWins(vs, held.containsKey(url) ? M(held.get(url)[0]) : null)) {
        if (held.containsKey(url)) {
          lostVs.add((String) held.get(url)[1]);
        }
        held.put(url, new Object[] {vs, f.getFileName().toString()});
        localVs.put(url, vs.get("id"));
      } else {
        lostVs.add(f.getFileName().toString());
      }
    }
    if (expansionBundle != null) {
      expansionBundle = M(deepCopy(expansionBundle));
      prepare(expansionBundle, null);
    }
    if (expansionBundle != null) {
      for (Object entry : list(expansionBundle, "entry")) {
        Map<String, Object> vs = getm(entry, "resource");
        Object lang = null;
        for (Object p : list(get(vs, "expansion", new LinkedHashMap<>()), "parameter")) {
          if (eq(get(p, "name"), "displayLanguage")) {
            lang = or(get(p, "valueCode"), get(p, "valueString"));
            break;
          }
        }
        boolean here = T(lang) && sameLang(lang, LANG.get());
        int rank = here ? 0 : lang == null ? 1 : 2;
        for (Map<String, Object> c : flattenContains(list(get(vs, "expansion", new LinkedHashMap<>()), "contains"))) {
          K key = new K(c.get("system"), c.get("code"));
          Object d = !here && !LANG.get().equals(DEFAULT_LANG.get()) ? designated(c) : null;
          d = T(d) ? d : c.get("display");
          int r = eq(d, c.get("display")) ? rank : 0;
          if (T(d) && !eq(d, c.get("code")) && r < knownRank.getOrDefault(key, 3)) {
            known.put(key, d);
            knownRank.put(key, r);
          }
        }
        Object url = vs.get("url");
        if (!expansions.containsKey(url) || here) {
          expansions.put(url, vs);
        }
      }
    } else {
      warn(out.resolve("expansions.json") + " missing, coded values will list codes only for value sets that are plain lists from HL7 packages");
    }
  }

  /**
   * Whether resource r takes a canonical URL from held, the guide's resource already holding it: always when none does, never from one of
   * another type (the index's own order decides), else when r ranks first by being listed in the IG's resources, then by the highest version,
   * then by an id equal to the URL's last segment, then by the lower id.
   */
  boolean canonWins(Map<String, Object> r, Map<String, Object> held) {
    if (held == null) {
      return true;
    }
    if (!eq(r.get("resourceType"), held.get("resourceType"))) {
      return false;
    }
    boolean a = listed.contains(str(r.get("resourceType")) + "/" + str(r.get("id")));
    boolean b = listed.contains(str(held.get("resourceType")) + "/" + str(held.get("id")));
    if (a != b) {
      return a;
    }
    int c = semverCompare(str(or(r.get("version"), "")), str(or(held.get("version"), "")));
    if (c != 0) {
      return c > 0;
    }
    a = str(r.get("id")).equals(rpartition(rstrip(str(or(r.get("url"), "")), "/"), "/")[2]);
    b = str(held.get("id")).equals(rpartition(rstrip(str(or(held.get("url"), "")), "/"), "/")[2]);
    if (a != b) {
      return a;
    }
    return str(r.get("id")).compareTo(str(held.get("id"))) < 0;
  }

  /** A warning, given once though the views are built again for each language. */
  void warn(String s) {
    if (!warnings.contains(s)) {
      warnings.add(s);
    }
  }

  /** A warning given every time, as generate.py prints these directly. */
  void warnEach(String s) {
    warnings.add(s);
  }

  // ---------- files ----------

  /** The files of a folder matching a glob (only * and ? are special), sorted by name. */
  static List<Path> glob(Path dir, String pattern) {
    List<Path> out = new ArrayList<>();
    if (dir == null || !Files.isDirectory(dir)) {
      return out;
    }
    StringBuilder rx = new StringBuilder();
    for (char c : pattern.toCharArray()) {
      rx.append(c == '*' ? ".*" : c == '?' ? "." : Pattern.quote(String.valueOf(c)));
    }
    Pattern p = Pattern.compile(rx.toString(), Pattern.DOTALL);
    try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
      for (Path f : ds) {
        if (p.matcher(f.getFileName().toString()).matches()) {
          out.add(f);
        }
      }
    } catch (IOException e) {
      return out;
    }
    out.sort((a, b) -> a.getFileName().toString().compareTo(b.getFileName().toString()));
    return out;
  }

  static String readText(Path f) {
    try {
      byte[] bytes = Files.readAllBytes(f);
      String s = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
      return s.startsWith("﻿") ? s.substring(1) : s;
    } catch (CharacterCodingException e) {
      throw new ValueError(f + " is not UTF-8", e);
    } catch (IOException e) {
      throw new FHIRException("cannot read " + f + ": " + e.getMessage(), e);
    }
  }

  static Object parse(String text, String where) {
    try {
      return fromJson(JsonParser.parse(text, false, true));
    } catch (Exception e) {
      throw new ValueError(where + " is not JSON: " + e.getMessage(), e);
    }
  }

  /** A fresh copy of a JSON file, as Python's json.loads gives on every call. */
  Object load(Path f) {
    Object r = parsed.get(f);
    if (r == null) {
      r = read(f);
      parsed.put(f, r);
    }
    return deepCopy(r);
  }

  /** load without the cache, for files read once in bulk. */
  Object read(Path f) {
    String text = readText(f);
    Object r = parse(text, f.toString());
    prepare(r, text);
    return r;
  }

  static String stem(Path f) {
    String n = f.getFileName().toString();
    int i = n.lastIndexOf('.');
    return i > 0 ? n.substring(0, i) : n;
  }

  // ---------- lookups ----------

  Map<String, Object> sd(String pid) {
    if (!sds.containsKey(pid)) {
      throw new FHIRException("StructureDefinition-" + pid + ".json not found in " + out);
    }
    return sds.get(pid);
  }

  Map<String, Object> findInstance(String ref, Object within) {
    if (ref.startsWith("urn:")) {
      return M(bundleFor(within).get(ref));
    }
    exampleFor("");
    ref = sub("/_history/[^/]+$", "", ref);
    Map<String, Object> home = within != null ? bundleFor(within) : NO_BUNDLE;
    Object hit = home.get(ref);
    if (!T(hit)) {
      hit = null;
      for (Map.Entry<String, Object> en : home.entrySet()) {
        if (en.getKey().endsWith("/" + ref)) {
          hit = en.getValue();
          break;
        }
      }
    }
    if (hit != null) {
      return M(hit);
    }
    // an absolute RESTful URL names the record by its last Type/id, on whatever server
    Matcher rest = re("https?://\\S+/([A-Z][A-Za-z]+/[A-Za-z0-9.-]{1,64})").matcher(ref);
    if (rest.matches() && isResource(partition(rest.group(1), "/")[0])) {
      ref = rest.group(1);
      hit = home.get(ref);
      if (!T(hit)) {
        hit = null;
        for (Map.Entry<String, Object> en : home.entrySet()) {
          if (en.getKey().endsWith("/" + ref)) {
            hit = en.getValue();
            break;
          }
        }
      }
      if (hit != null) {
        return M(hit);
      }
    }
    Path f = out.resolve(ref.replace("/", "-") + ".json");
    if (fullmatch("[A-Za-z]+/[A-Za-z0-9.-]{1,64}", ref) && Files.exists(f)) {
      return M(load(f));
    }
    Map<String, Object> b = bundled.get(ref);
    return T(b) ? b : depExample(ref);
  }

  Map<String, Object> depExample(String ref) {
    if (depExamples == null) {
      packages();
      depExamples = new HashMap<>();
      for (Path p : depPkgs) {
        for (Object[] x : exampleFiles(p)) {
          depExamples.putIfAbsent(str(x[0]) + "/" + str(x[1]), (Path) x[2]);
        }
      }
    }
    Path f = depExamples.get(ref);
    return f != null ? M(load(f)) : null;
  }

  /**
   * (resourceType, id, file) of the examples in a package's example folders, such as example/ or examples/, from a folder's .index.json or,
   * without one, from its files.
   */
  List<Object[]> exampleFiles(Path pkg) {
    List<Object[]> out = new ArrayList<>();
    for (Path d : glob(pkg, "example*")) {
      if (!Files.isDirectory(d)) {
        continue;
      }
      Path idx = d.resolve(".index.json");
      if (Files.exists(idx)) {
        for (Object e : list(load(idx), "files")) {
          if (T(get(e, "resourceType")) && T(get(e, "id")) && T(get(e, "filename"))) {
            out.add(new Object[] {get(e, "resourceType"), get(e, "id"), d.resolve(str(get(e, "filename")))});
          }
        }
        continue;
      }
      for (Path f : glob(d, "*.json")) {
        Object r;
        try {
          r = load(f);
        } catch (ValueError | FHIRException e) {
          continue;
        }
        if (r instanceof Map && get(r, "resourceType") instanceof String && get(r, "id") instanceof String) {
          out.add(new Object[] {get(r, "resourceType"), get(r, "id"), f});
        }
      }
    }
    return out;
  }

  /** The example instance with an identifier, of rtype when given: in the Bundle holding within, else anywhere in the guide. */
  Map<String, Object> findIdentified(Map<String, Object> ident, Object rtype, Object within) {
    Object value = ident.get("value");
    Object system = ident.get("system");
    if (!(value instanceof String)) {
      return null;
    }
    if (identified == null) {
      identified = new HashMap<>();
      exampleFor("");
      for (Path f : glob(out, "*-*.json")) {
        if (CONFORMANCE.contains(split(f.getFileName().toString(), "-").get(0))) {
          continue;
        }
        Object r;
        try {
          r = load(f);
        } catch (ValueError e) {
          continue;
        }
        if (!(r instanceof Map)) {
          continue;
        }
        List<Object> xs = new ArrayList<>();
        xs.add(r);
        if (eq(get(r, "resourceType"), "Bundle")) {
          for (Object e : asList(get(r, "entry"))) {
            if (e instanceof Map && get(e, "resource") instanceof Map) {
              xs.add(get(e, "resource"));
            }
          }
        }
        for (Object x : xs) {
          for (Object i : asList(get(x, "identifier"))) {
            if (i instanceof Map && get(i, "value") instanceof String) {
              identified.computeIfAbsent((String) get(i, "value"), k -> new ArrayList<>()).add(new Object[] {get(i, "system"), x});
            }
          }
        }
      }
    }
    List<Map<String, Object>> hits = new ArrayList<>();
    for (Object[] h : identified.getOrDefault(value, List.of())) {
      if ((!T(system) || !T(h[0]) || eq(h[0], system)) && (!T(rtype) || eq(get(h[1], "resourceType"), rtype))) {
        hits.add(M(h[1]));
      }
    }
    if (within != null) {
      Collection<Object> home = bundleFor(within).values();
      for (Map<String, Object> x : hits) {
        for (Object y : home) {
          if (eq(x, y)) {
            return x;
          }
        }
      }
    }
    return hits.isEmpty() ? null : hits.get(0);
  }

  Map<String, Object> bundleFor(Object r) {
    exampleFor("");
    while (copies.containsKey(new Id(r))) {
      r = copies.get(new Id(r));
    }
    List<Object[]> homes = r instanceof Map ? bundleOf.getOrDefault(refOf(M(r)), List.of()) : List.of();
    for (Object[] h : homes) {
      if (h[0] == r) {
        if (T(h[1])) {
          return M(h[1]);
        }
        break;
      }
    }
    for (Object[] h : homes) {
      if (eq(h[0], r)) {
        if (T(h[1])) {
          return M(h[1]);
        }
        break;
      }
    }
    return homes.isEmpty() ? NO_BUNDLE : M(homes.get(0)[1]);
  }

  /** Type/id of an example instance; a Bundle entry without an id goes by the last part of its fullUrl. */
  String refOf(Map<String, Object> x) {
    String r = refOf.get(new Id(x));
    return T(r) ? r : str(x.get("resourceType")) + "/" + str(x.get("id"));
  }

  Map<String, Object> instance(String ref) {
    Map<String, Object> r = findInstance(ref, null);
    if (r == null) {
      warn("example " + ref + " not found");
    }
    return r;
  }

  Map<String, Object> sdByUrl(Object urlO) {
    String[] p = partition(str(or(urlO, "")), "|");
    String url = p[0];
    String ver = p[2];
    if (byUrl.containsKey(url) && (ver.isEmpty() || eq(byUrl.get(url).get("version"), ver))) {
      return byUrl.get(url);
    }
    if (!ver.isEmpty() && packages().containsKey(url + "|" + ver)) {
      url = url + "|" + ver;
    } else if (byUrl.containsKey(url)) {
      return byUrl.get(url);
    }
    Path f = packages().get(url);
    if (f != null && !sdCache.containsKey(url)) {
      Map<String, Object> sd = M(load(f));
      sdCache.put(url, sd != null && eq(sd.get("resourceType"), "StructureDefinition") ? normalize(sd, this::warn) : null);
    }
    return M(sdCache.get(url));
  }

  Map<String, Object> baseOf(Map<String, Object> sd) {
    String url = str(or(sd.get("baseDefinition"), ""));
    if (url.isEmpty() || url.equals("http://hl7.org/fhir/StructureDefinition/" + str(sd.get("type"))) || eq(sd.get("kind"), "logical") && List.of(
      "http://hl7.org/fhir/StructureDefinition/Base", "http://hl7.org/fhir/StructureDefinition/Element").contains(url)) {
      return null;
    }
    Map<String, Object> own = byUrl.get(split(url, "|").get(0));
    if (T(own)) {
      // one of the guide's own profiles: its page in the guide
      return dict("title", titleFor(url), "page", "StructureDefinition-" + str(own.get("id")) + ".html");
    }
    Map<String, Object> base = or(sdByUrl(url), new LinkedHashMap<>());
    return dict("title", titleFor(url), "href", webPage(url, base.get("version")));
  }

  /**
   * The published page of a resource from a dependency package, from its spec.internals; None when unknown. With a version, the page of that
   * version's release when the package cache holds it.
   */
  String webPage(Object url, Object version) {
    Path f = packages().get(url);
    if (f == null) {
      return null;
    }
    Path dir = T(version) ? releaseOf(f.getParent(), str(url), version) : f.getParent();
    if (!internals.containsKey(dir)) {
      Path spec = dir.resolve("other").resolve("spec.internals");
      Map<String, Object> sp = Files.exists(spec) ? M(parse(readText(spec), spec.toString())) : new LinkedHashMap<>();
      Path pj = dir.resolve("package.json");
      Object web = or(Files.exists(pj) ? get(parse(readText(pj), pj.toString()), "url") : null, get(sp, "webUrl", ""));
      internals.put(dir, new Object[] {get(sp, "paths", new LinkedHashMap<>()), rstrip(str(web), "/")});
    }
    Object[] in = internals.get(dir);
    Object paths = in[0];
    String web = (String) in[1];
    Object page = or(get(paths, str(url)), get(paths, str(url) + "|" + str(version)));
    return T(page) && T(web) ? web + "/" + str(page) : null;
  }

  /**
   * The cached release of a package that holds a resource at the given version, as US Core 7.0.0 for a binding to one of its value sets with
   * |7.0.0 when the guide depends on 6.1.0; the package itself when there is none.
   */
  Path releaseOf(Path pkgDir, String url, Object version) {
    List<Object> key = List.of(pkgDir, url, version);
    if (!releases.containsKey(key)) {
      Path meta = pkgDir.resolve("package.json");
      Object name = Files.exists(meta) ? get(parse(readText(meta), meta.toString()), "name") : null;
      Path found = pkgDir;
      for (Path d : T(name) ? packageDirs : List.<Path>of()) {
        Path other = d.resolve(str(name) + "#" + str(version)).resolve("package");
        Path idx = other.resolve(".index.json");
        if (!other.equals(pkgDir) && Files.exists(idx)) {
          boolean hit = false;
          for (Object e : list(load(idx), "files")) {
            if (eq(get(e, "url"), url) && eq(get(e, "version"), version)) {
              hit = true;
              break;
            }
          }
          if (hit) {
            found = other;
            break;
          }
        }
      }
      releases.put(key, found);
    }
    return releases.get(key);
  }

  /**
   * A code system's name for readers, never its URI or OID: its title, a known name, the title of a NamingSystem for it, the words of its
   * address, or for an OID the name of the coding slice a profile of the guide gives it; '' when there are none.
   */
  Object systemTitle(Object url) {
    Map<String, Object> cs = packages().containsKey(url) ? M(load(packages().get(url))) : new LinkedHashMap<>();
    String u = str(url);
    return or(get(cs, "title"), get(cs, "name"), SYSTEM_NAMES.get(u), SYSTEM_NAMES.get(rstrip(u, "/").replace("https:", "http:")), namingTitle(u),
      addressWords(u), sliceTitle(u));
  }

  /**
   * 'Any code from' the code system of an implicit value set, named by its title or, for a .../vs with none, by its web address's host, as NZMT
   * for http://nzmt.org.nz/vs; '' for any other value set.
   */
  String implicitTitle(String url) {
    String system = implicitSystem(url);
    Object nameO = system != null ? systemTitle(system) : "";
    String name = T(nameO) ? str(nameO) : "";
    if (system != null && name.isEmpty() && url.endsWith("/vs")) {
      String host = split(sub("^(?:www|fhir|terminology|tx)\\.", "", split(sub("^\\w+://", "", system), "/").get(0)), ".").get(0);
      name = isAlpha(host) ? len(host) <= 5 ? upper(host) : capitalize(host) : "";
    }
    return !name.isEmpty() ? anyCode(name) : "";
  }

  /** The title of a NamingSystem of the guide or its packages that has the URI or OID as an identifier. */
  Object namingTitle(String url) {
    if (naming == null) {
      naming = new HashMap<>();
      packages();
      List<Path> files = new ArrayList<>(glob(out, "NamingSystem-*.json"));
      List<Path> pk = new ArrayList<>();
      pk.add(corePkg);
      pk.addAll(depPkgs);
      for (Path p : pk) {
        Path idx = p != null ? p.resolve(".index.json") : null;
        if (idx != null && Files.exists(idx)) {
          for (Object e : list(load(idx), "files")) {
            if (eq(get(e, "resourceType"), "NamingSystem") && T(get(e, "filename"))) {
              files.add(p.resolve(str(get(e, "filename"))));
            }
          }
        }
      }
      for (Path f : files) {
        Map<String, Object> ns;
        try {
          ns = M(load(f));
        } catch (ValueError | FHIRException e) {
          continue;
        }
        if (ns == null) {
          continue;
        }
        String about = rstrip(str(plain(firstSentence(str(or(ns.get("description"), ""))))), ".");
        Object title = or(ns.get("title"), 0 < len(about) && len(about) <= 80 ? about : ns.get("name") instanceof String ? humanize((String) ns.get("name")) : null);
        for (Object u : T(title) ? list(ns, "uniqueId") : List.of()) {
          String v = str(or(get(u, "value"), ""));
          String key = eq(get(u, "type"), "oid") && !v.startsWith("urn:") ? "urn:oid:" + v : v;
          naming.putIfAbsent(canonicalKey(key), title);
        }
      }
    }
    return naming.get(canonicalKey(url));
  }

  /** The name of a coding slice that a profile of the guide fixes to this system, as SKS for urn:oid:1.2.208.176.2.4. */
  String sliceTitle(String url) {
    if (sliceNames == null) {
      sliceNames = new HashMap<>();
      for (Map<String, Object> sd : sds.values()) {
        for (Map<String, Object> e : elements(sd, "snapshot")) {
          Matcher m = re("\\.coding:([^.:]+)(\\.system)?$").matcher(str(get(e, "id", "")));
          if (!m.find()) {
            continue;
          }
          Object fixed = fixedValue(e);
          Object system = m.group(2) != null ? fixed : fixed instanceof Map ? get(fixed, "system") : null;
          if (system instanceof String && !re("(?:coding|code)?\\d*", Pattern.CASE_INSENSITIVE).matcher(m.group(1)).matches()) {
            sliceNames.putIfAbsent(system, humanize(m.group(1)));
          }
        }
      }
    }
    return sliceNames.get(url);
  }

  String titleFor(String url) {
    Map<String, Object> sd = sdByUrl(url);
    if (T(sd)) {
      return sdTitle(sd);
    }
    // a profile outside the packages: its id in words
    List<String> segs = split(rstrip(split(url, "|").get(0), "/"), "/");
    return nameWords(segs.get(segs.size() - 1));
  }

  /**
   * Reference target names joined, a FHIR type's name in words when the titles beside it write type names so (NutritionOrder / Care Plan as
   * Nutrition Order / Care Plan), not when they run them together (PractitionerRole (EU core)).
   */
  String targetText(List<?> namesIn) {
    List<String> names = new ArrayList<>();
    for (Object x : namesIn) {
      names.add(str(x));
    }
    Map<String, String> types = typeNames();
    List<String> titles = new ArrayList<>();
    for (String x : names) {
      if (!eq(types.get(fold(x)), x)) {
        titles.add(x);
      }
    }
    boolean words = false;
    boolean joined = false;
    for (String x : titles) {
      for (String t : types.values()) {
        words |= re("\\b" + String.join(" ", splitName(t)) + "\\b", Pattern.CASE_INSENSITIVE).matcher(x).find();
        joined |= re("\\b" + t + "\\b").matcher(x).find();
      }
    }
    boolean spaced = words && !joined;
    List<String> out = new ArrayList<>();
    for (String x : names) {
      out.add(spaced && eq(types.get(fold(x)), x) ? String.join(" ", splitName(x)) : x);
    }
    return String.join(" / ", out);
  }

  /** A title without the guide's titlePrefix, unless that leaves a single word, as WEST-A Patient would read as Patient. */
  String shortTitle(String title) {
    String rest = !prefix.isEmpty() && title.startsWith(prefix) ? title.substring(prefix.length()) : title;
    return splitWs(rest).size() > 1 ? rest : title;
  }

  /** Folded name -> the run-together, mixed-case way the guide writes it, as MedCom, eHealth or DigiDOT. */
  Map<String, String> brands() {
    if (brands == null) {
      List<Object> texts = new ArrayList<>(Arrays.asList(ig.get("title"), ig.get("name"), ig.get("publisher"), ig.get("description")));
      for (Map<String, Object> sd : sds.values()) {
        for (String k : List.of("title", "description", "publisher")) {
          texts.add(sd.get(k));
        }
      }
      List<String> strs = new ArrayList<>();
      for (Object t : texts) {
        if (t instanceof String) {
          strs.add((String) t);
        }
      }
      Map<String, Map<String, Integer>> found = new LinkedHashMap<>();
      for (String w : findall("\\b[A-Za-z]*[a-z][A-Z][A-Za-z]*\\b", String.join(" ", strs))) {
        // a name of two parts, one of them short, rather than an id such as MedComCorePatient or QuestionnaireLinkage
        List<String> parts = splitName(w);
        if (len(w) > 8 || parts.size() != 2 || Math.min(len(parts.get(0)), len(parts.get(1))) > 3) {
          continue;
        }
        // nor a phrase run together, as partOf or MotherOf
        if (parts.stream().anyMatch(x -> LINK_WORDS.contains(lower(x)))) {
          continue;
        }
        found.computeIfAbsent(fold(w), k -> new LinkedHashMap<>()).merge(w, 1, Integer::sum);
      }
      // but not FHIR's own names, as MedicationRequest
      brands = new HashMap<>();
      for (Map.Entry<String, Map<String, Integer>> en : found.entrySet()) {
        if (!typeNames().containsKey(en.getKey())) {
          brands.put(en.getKey(), mostFrequent(en.getValue()));
        }
      }
    }
    return brands;
  }

  /** max(v, key=v.get): the first of the most frequent. */
  private static String mostFrequent(Map<String, Integer> v) {
    String best = null;
    for (Map.Entry<String, Integer> en : v.entrySet()) {
      if (best == null || en.getValue() > v.get(best)) {
        best = en.getKey();
      }
    }
    return best;
  }

  /** An id or code name in words (KT2_Patient as KT2 Patient), keeping names the guide writes run together (MedCom) and acronyms it writes in capitals (PHD). */
  String nameWords(String name) {
    List<String> words = splitName(name);
    Map<String, String> brands = brands();
    Map<String, String> cases = acronymCase();
    // a realm an id starts with, as us in us-core-patient
    if (words.size() > 1 && REALMS.contains(lower(words.get(0)))) {
      words.set(0, upper(words.get(0)));
    }
    List<String> out = new ArrayList<>();
    int i = 0;
    while (i < words.size()) {
      Integer jj = null;
      for (int j = words.size(); j > i; j--) {
        if (brands.containsKey(fold(String.join("", words.subList(i, j))))) {
          jj = j;
          break;
        }
      }
      if (jj != null) {
        out.add(brands.get(fold(String.join("", words.subList(i, jj)))));
        i = jj;
        continue;
      }
      String w = words.get(i);
      if (isAlpha(w) && upperCount(w) <= 1) {
        // a run-together type name in words (activitydefinition, Careteam)
        String full = typeNames().get(fold(w));
        String c = cases.get(fold(w));
        w = T(c) ? c : full != null && isTitle(w) ? String.join(" ", splitName(full)) : full != null ? lower(humanize(full)) : w;
      }
      out.add(w);
      i++;
    }
    String text = String.join(" ", out);
    return isLower(head(text, 1)) && match("[a-z]+[A-Z]", text) == null ? cap1(text) : text;
  }

  /** str.istitle() for a word of letters. */
  private static boolean isTitle(String w) {
    return !w.isEmpty() && (Character.isUpperCase(w.codePointAt(0)) || Character.isTitleCase(w.codePointAt(0)))
      && (w.length() == Character.charCount(w.codePointAt(0)) || isLower(w.substring(Character.charCount(w.codePointAt(0))))
        || w.substring(Character.charCount(w.codePointAt(0))).codePoints().noneMatch(Character::isLetter));
  }

  /** The base resource and datatype names of two or more words, folded, e.g. careteam -> CareTeam. */
  Map<String, String> typeNames() {
    if (typeNames == null) {
      packages();
      typeNames = new HashMap<>();
      Path idx = corePkg != null ? corePkg.resolve(".index.json") : null;
      for (Object f : idx != null && Files.exists(idx) ? list(load(idx), "files") : List.of()) {
        if (eq(get(f, "resourceType"), "StructureDefinition") && in(get(f, "kind"), List.of("resource", "complex-type")) && eq(get(f, "id"), get(f, "type"))
          && splitName(str(get(f, "id"))).size() > 1) {
          typeNames.put(fold(str(get(f, "id"))), str(get(f, "id")));
        }
      }
    }
    return typeNames;
  }

  /** Folded word -> its casing where the guide's profiles write it only as an acronym, e.g. gfe -> GFE or moh -> MoH. */
  Map<String, String> acronymCase() {
    if (acronymCase == null) {
      Map<String, Map<String, Integer>> acr = new LinkedHashMap<>();
      Map<String, Integer> words = new HashMap<>();
      for (Map<String, Object> sd : sds.values()) {
        List<String> texts = new ArrayList<>();
        for (Object t : List.of(or(sd.get("title"), 0L), or(sd.get("description"), 0L))) {
          if (t instanceof String) {
            texts.add((String) t);
          }
        }
        for (Map<String, Object> e : elements(sd, "snapshot")) {
          for (String k : List.of("short", "definition", "comment")) {
            if (e.get(k) instanceof String) {
              texts.add((String) e.get(k));
            }
          }
        }
        for (String w : findall("[A-Za-z][A-Za-z0-9]*", String.join(" ", texts))) {
          // HTTP methods, listed in every Bundle's request.method short, are no acronyms (Injection patch site)
          if (List.of("GET", "HEAD", "POST", "PUT", "DELETE", "PATCH").contains(w)) {
            continue;
          }
          if (w.length() <= 6 && upperCount(w) > 1 && !isDigit(w.substring(1))) {
            acr.computeIfAbsent(fold(w), k -> new LinkedHashMap<>()).merge(w, 1, Integer::sum);
          } else if (isLower(w) || isLower(w.substring(1))) {
            words.merge(fold(w), 1, Integer::sum);
          }
        }
      }
      acronymCase = new HashMap<>();
      for (Map.Entry<String, Map<String, Integer>> en : acr.entrySet()) {
        int sum = en.getValue().values().stream().mapToInt(Integer::intValue).sum();
        if (sum > 3 * words.getOrDefault(en.getKey(), 0)) {
          acronymCase.put(en.getKey(), mostFrequent(en.getValue()));
        }
      }
    }
    return acronymCase;
  }

  /** Leading words most of the guide's profile ids share, such as krcore or usdf, folded. */
  Set<String> idPrefixes() {
    if (idPrefixes == null) {
      Map<String, Integer> count = new LinkedHashMap<>();
      for (Object i : sds.keySet()) {
        List<String> words = splitName(str(i));
        for (int k : new int[] {1, 2}) {
          if (words.size() > k) {
            count.merge(fold(String.join("", words.subList(0, k))), 1, Integer::sum);
          }
        }
      }
      idPrefixes = new HashSet<>();
      for (Map.Entry<String, Integer> en : count.entrySet()) {
        if (!en.getKey().isEmpty() && en.getValue() >= Math.max(2, 0.4 * sds.size())) {
          idPrefixes.add(en.getKey());
        }
      }
    }
    return idPrefixes;
  }

  String sdTitle(Map<String, Object> sd) {
    String title = str(or(sd.get("title"), sd.get("name"), sd.get("id")));
    // a title that is an id or code name, such as KT2_Patient, ehealth-patient, or a profile with only a name, such as MedComCorePatient
    if (fullmatch("[A-Za-z0-9]+(?:[_.-][A-Za-z0-9]+)+", title)
      || eq(sd.get("derivation"), "constraint") && fullmatch("[A-Za-z0-9]+", title) && search("[a-z][A-Z]", title)) {
      // a prefix most of the guide's ids share, as bc- in bc-VitaminKAdministration, in capitals when short, as slice labels have it, else dropped
      Matcher head = match("([a-z]+)[_.-](?=[A-Za-z0-9])", title);
      if (head != null && idPrefixes().contains(head.group(1))) {
        String rest = title.substring(head.end());
        title = len(head.group(1)) <= 3 ? upper(head.group(1)) + " " + rest : splitName(rest).size() > 1 ? rest : title;
      }
      title = nameWords(title);
    }
    return shortTitle(title);
  }

  /** Texts that say nothing about an element: base extension texts and a datatype's own description. */
  Set<String> generic(List<String> types) {
    List<String> key = List.copyOf(types);
    if (!genericCache.containsKey(key)) {
      Set<String> out = new HashSet<>();
      for (String x : GENERIC) {
        out.add(textKey(x));
      }
      for (String t : types) {
        Map<String, Object> sd = or(sdByUrl("http://hl7.org/fhir/StructureDefinition/" + t), new LinkedHashMap<>());
        List<Map<String, Object>> els = elements(sd, "snapshot");
        Map<String, Object> root = !eq(sd.get("kind"), "resource") && !els.isEmpty() ? els.get(0) : new LinkedHashMap<>();
        for (String k : List.of(textKey(root.get("short")), textKey(root.get("definition")))) {
          if (!k.isEmpty()) {
            out.add(k);
          }
        }
        // and the base text of the part of another datatype it is, as CodeableConcept.coding's 'Code defined by a terminology system'
        for (String path : DATATYPE_PARTS.getOrDefault(t, List.of())) {
          Map<String, Object> owner = or(sdByUrl("http://hl7.org/fhir/StructureDefinition/" + split(path, ".").get(0)), new LinkedHashMap<>());
          Map<String, Object> part = new LinkedHashMap<>();
          for (Map<String, Object> x : elements(owner, "snapshot")) {
            if (eq(x.get("path"), path)) {
              part = x;
              break;
            }
          }
          for (String k : List.of(textKey(part.get("short")), textKey(part.get("definition")))) {
            if (!k.isEmpty()) {
              out.add(k);
            }
          }
        }
      }
      genericCache.put(key, out);
    }
    return genericCache.get(key);
  }

  String examplePage(String ref, Object within) {
    if (!T(ref)) {
      return null;
    }
    exampleFor("");
    String name = ref.replace("/", "-");
    boolean mine = Files.exists(out.resolve(name + ".json"));
    if (within != null && !(mine && (str(get(within, "resourceType")) + "/" + str(get(within, "id"))).equals(ref))) {
      Map<String, Object> home = bundleFor(within);
      for (Object x : home.values()) {
        if (x instanceof Map && refOf(M(x)).equals(ref)) {
          return fullPage.get(new Id(home));
        }
      }
    }
    return mine ? name : bundlePage.get(ref);
  }

  private void claim(List<Object[]> found, boolean entry, Map<String, List<Object>> declared) {
    for (Object[] xs : found) {
      Map<String, Object> x = M(xs[0]);
      long size = (Long) xs[1];
      String ref = (String) xs[2];
      // the IG may list a Bundle as an example of a profile on one of its entries
      List<Object> profs = new ArrayList<>(list(get(x, "meta", new LinkedHashMap<>()), "profile"));
      for (Object p : declared.getOrDefault(ref, List.of())) {
        if (eq(get(or(byUrl.get(p), new LinkedHashMap<>()), "type", x.get("resourceType")), x.get("resourceType"))) {
          profs.add(p);
        }
      }
      LinkedHashSet<String> unique = new LinkedHashSet<>();
      for (Object p : profs) {
        if (p instanceof String) {
          unique.add(split((String) p, "|").get(0));
        }
      }
      for (String prof : unique) {
        claims.computeIfAbsent(prof, k -> new ArrayList<>()).add(new Object[] {size, ref, fields(xs.length > 3 ? xs[3] : x), entry ? x : null});
      }
    }
  }

  String exampleFor(String url) {
    if (examples == null) {
      examples = new HashMap<>();
      claims = new LinkedHashMap<>();
      bundled = new HashMap<>();
      bundleOf = new HashMap<>();
      bundlePage = new HashMap<>();
      fullPage = new HashMap<>();
      Map<String, Object[]> best = new LinkedHashMap<>();
      Map<String, List<Object>> declared = new HashMap<>();
      List<Object[]> bundledFound = new ArrayList<>();
      List<Object> listed = new ArrayList<>(list(getm(ig, "definition"), "resource"));
      for (Object pk : list(ig, "package")) {
        listed.addAll(list(pk, "resource"));
      }
      for (Object res : listed) {
        Object refO = res instanceof Map ? get(or(get(res, "reference"), new LinkedHashMap<>()), "reference") : null;
        if (!T(refO)) {
          continue;
        }
        String ref = str(refO);
        for (Object prof : asList(or(get(res, "exampleCanonical"), T(get(res, "isExample")) ? get(res, "profile") : null))) {
          declared.computeIfAbsent(ref, k -> new ArrayList<>()).add(prof);
        }
        String exampleFor = partition(str(or(get(or(get(res, "exampleFor"), new LinkedHashMap<>()), "reference"), "")), "/")[2];
        if (sds.containsKey(exampleFor)) {
          declared.computeIfAbsent(ref, k -> new ArrayList<>()).add(sds.get(exampleFor).get("url"));
        }
      }
      for (Path f : glob(out, "*-*.json")) {
        String kind = split(f.getFileName().toString(), "-").get(0);
        if (List.of("package", "expansions", "qa").contains(kind)) {
          continue;
        }
        Object ro;
        try {
          ro = load(f);
        } catch (ValueError e) {
          continue;
        }
        if (!(ro instanceof Map) || !M(ro).containsKey("id")) {
          continue;
        }
        Map<String, Object> r = M(ro);
        // conformance resources only claim profiles; their codings are not example data
        for (Object[] cl : CONFORMANCE.contains(kind) ? List.<Object[]>of() : langCodings(r, null)) {
          Map<String, Object> c = M(cl[0]);
          if (T(c.get("display"))) {
            // a display in another language than the views' only names a code that nothing else names, unless translated
            Object d = translation(c.get("_display"));
            boolean mine = T(d) || sameLang(or(cl[1], DEFAULT_LANG.get()), LANG.get());
            (mine ? seen : seenOther).putIfAbsent(new K(c.get("system"), c.get("code")), T(d) ? d : c.get("display"));
          }
        }
        long fsize;
        try {
          fsize = Files.size(f);
        } catch (IOException e) {
          fsize = 0;
        }
        List<Object[]> found = new ArrayList<>();
        found.add(new Object[] {r, fsize, str(r.get("resourceType")) + "/" + str(r.get("id"))});
        List<Map<String, Object>> entries = new ArrayList<>();
        for (Object e : list(r, "entry")) {
          if (eq(r.get("resourceType"), "Bundle") && e instanceof Map && get(e, "resource") instanceof Map
            && (has(get(e, "resource"), "id") || get(e, "fullUrl") instanceof String)) {
            entries.add(M(e));
          }
        }
        Map<String, Object> full = new LinkedHashMap<>();
        for (Map<String, Object> e : entries) {
          if (e.get("fullUrl") instanceof String) {
            full.put((String) e.get("fullUrl"), e.get("resource"));
          }
        }
        for (Map<String, Object> e : entries) {
          Map<String, Object> x = M(e.get("resource"));
          if (!x.containsKey("id")) {
            List<String> parts = Arrays.asList(((String) e.get("fullUrl")).split("[/:]", -1));
            refOf.put(new Id(x), str(x.get("resourceType")) + "/" + parts.get(parts.size() - 1));
          }
          String ref = refOf(x);
          bundleOf.computeIfAbsent(ref, k -> new ArrayList<>()).add(new Object[] {x, full});
          // one copy per Type/id across Bundles: one that claims a profile, then the largest
          boolean claims = T(get(get(x, "meta", new LinkedHashMap<>()), "profile"));
          long size = jsonDumpsLen(x);
          if (!Files.exists(out.resolve(ref.replace("/", "-") + ".json"))) {
            Object[] cur = best.getOrDefault(ref, new Object[] {false, 0L});
            boolean bigger = claims != (Boolean) cur[0] ? claims : size > (Long) cur[1];
            if (bigger) {
              bundled.put(ref, x);
              bundlePage.put(ref, stem(f));
              best.put(ref, new Object[] {claims, size});
            }
            // each copy claims its own profiles, so Bundles reusing an id each keep their example
            found.add(new Object[] {x, size, ref});
          }
          fullPage.put(new Id(full), stem(f));
        }
        // a contained resource claiming a profile reads its #refs and language from its container
        for (Object[] h : new ArrayList<>(found)) {
          Map<String, Object> holder = M(h[0]);
          for (Object c : asListOf(holder.get("contained"))) {
            if (c instanceof Map && get(c, "id") instanceof String && T(get(get(c, "meta", new LinkedHashMap<>()), "profile"))) {
              Map<String, Object> x = new LinkedHashMap<>(M(c));
              x.put("contained", holder.get("contained"));
              x.put("language", or(get(c, "language"), holder.get("language")));
              copies.put(new Id(x), holder);
              String ref = h[2] + "#" + get(c, "id");
              bundlePage.putIfAbsent(ref, stem(f));
              found.add(new Object[] {x, (long) jsonDumpsLen(c), ref, c});
            }
          }
        }
        claim(found.subList(0, 1), false, declared);
        bundledFound.addAll(found.subList(1, found.size()));
      }
      claim(bundledFound, true, declared);
      for (Map.Entry<String, List<Object[]>> en : claims.entrySet()) {
        long most = 0;
        for (Object[] c : en.getValue()) {
          most = Math.max(most, (Long) c[2]);
        }
        Object[] pick = null;
        for (Object[] c : en.getValue()) {
          if ((Long) c[2] * 3 >= most * 2 && (pick == null || (Long) c[0] > (Long) pick[0])) {
            pick = c;
          }
        }
        examples.put(en.getKey(), new Object[] {pick[0], pick[1]});
        claimed.put(en.getKey(), M(pick[3]));
      }
    }
    Object[] e = examples.get(url);
    return e == null ? null : (String) e[1];
  }

  /** The very Bundle entry picked as the profile's example, when Bundles hold other copies of its Type/id. */
  Map<String, Object> claimed(String url) {
    exampleFor(url);
    return claimed.get(url);
  }

  List<String> instancesOf(String url) {
    exampleFor(url);
    List<Object[]> l = new ArrayList<>(claims.getOrDefault(url, List.of()));
    l.sort((a, b) -> Long.compare((Long) b[0], (Long) a[0]));
    List<String> out = new ArrayList<>();
    for (Object[] x : l) {
      if (!out.contains((String) x[1])) {
        out.add((String) x[1]);
      }
    }
    return out;
  }

  /** What a reference points to, for readers: a summary of the resource, else its type in plain words, else ''. */
  String describe(String ref, Object within) {
    Object[] st = summaryOf(ref, within);
    if (T(st[1])) {
      return (String) st[1];
    }
    // Type/id, with any version, operation ($accept) or query after it, or a search (Type?...)
    Matcher m = re("(?:^|/)([A-Z][A-Za-z]+)(?:/[^/?#$]+(?:/_history/[^/?]+)?(?:/\\$[\\w-]+)?(?:\\?.*)?|\\?.*)$").matcher(ref);
    boolean hit = m.find();
    Object rtype = st[0] instanceof Map ? get(st[0], "resourceType") : hit && isResource(m.group(1)) ? m.group(1) : null;
    return rtype instanceof String ? humanize((String) rtype) : "";
  }

  boolean isResource(String name) {
    return eq(get(or(sdByUrl("http://hl7.org/fhir/StructureDefinition/" + name), new LinkedHashMap<>()), "kind"), "resource");
  }

  /** (resource, summary) of a reference: "#id" refers to a resource contained in `within`; either may be None. */
  Object[] summaryOf(String ref, Object within) {
    if (ref.startsWith("#")) {
      Map<String, Object> r = null;
      for (Object c : asListOf(get(or(within, new LinkedHashMap<>()), "contained"))) {
        if (c instanceof Map && eq(get(c, "id"), ref.substring(1))) {
          r = M(c);
          break;
        }
      }
      if (r == null || describing.contains(new Id(r))) {
        return new Object[] {r, null};
      }
      describing.add(new Id(r));
      try {
        return new Object[] {r, summarize(r, within)};
      } finally {
        describing.remove(new Id(r));
      }
    }
    K key = new K("summary", ref, new Id(bundleFor(within)));
    if (describeCache.containsKey(key)) {
      return describeCache.get(key);
    }
    describeCache.put(key, new Object[] {null, null});
    Map<String, Object> r = ref.contains("/") || ref.startsWith("urn:") ? findInstance(ref, within) : null;
    Object[] v = new Object[] {r, T(r) ? summarize(r, null) : null};
    describeCache.put(key, v);
    return v;
  }

  private String part(Object v, Map<Object, Object> codes, Object container) {
    if (v instanceof List && !L(v).isEmpty() && L(v).get(0) instanceof Map && M(L(v).get(0)).containsKey("reference")) {
      v = L(v).get(0);
    }
    List<Object> vs = asListOf(v);
    if (!vs.isEmpty() && vs.stream().allMatch(x -> x instanceof String)) {
      // a canonical names what it points to; a text or code is said as is
      String local = canonical(vs.get(0));
      return local != null ? str(or(summaryOf(local, null)[1], "")) : ((String) vs.get(0)).contains("://") ? "" : clip(fmt(v, codes));
    }
    Object ref = v instanceof Map ? get(v, "reference") : null;
    ref = ref instanceof Map ? get(ref, "reference") : ref;
    if (ref instanceof String) {
      Object inner = get(v, "reference") instanceof Map ? get(v, "reference") : v;
      // a reference to nothing in the guide says nothing about this resource; nor does a display that is the record's id
      Object own = null;
      if (get(inner, "display") instanceof String) {
        Map<String, Object> found = findInstance((String) ref, container);
        Object d = get(inner, "display");
        own = !eq(d, rpartition((String) ref, "/")[2]) && !eq(d, found == null ? null : found.get("id")) ? d : null;
      }
      return T(own) ? (String) own : str(or(summaryOf((String) ref, container)[1], ""));
    }
    // a code without a display or text says nothing to a reader
    List<Map<String, Object>> cs = codingsIn(v);
    if (!cs.isEmpty() && asListOf(v).stream().noneMatch(x -> x instanceof Map && get(x, "text") instanceof String)
      && cs.stream().noneMatch(c -> T(c.get("display")) || T(codes.get(c.get("code"))))) {
      return "";
    }
    return fmt(v, codes);
  }

  private Object first(Map<String, Object> r, String k) {
    Object v = r;
    for (String seg : split(k, ".")) {
      v = v instanceof Map ? choice(M(v), seg) : null;
      v = v instanceof List && !L(v).isEmpty() && k.contains(".") ? L(v).get(0) : v;
    }
    return v;
  }

  private String what(Map<String, Object> r, List<String> keys, Map<Object, Object> codes, Object container) {
    for (String k : keys) {
      Object f = first(r, k);
      if (f instanceof Map || f instanceof List || k.equals("description") && f instanceof String) {
        String p = part(first(r, k), codes, container);
        if (T(p)) {
          return p;
        }
      }
    }
    return "";
  }

  String summarize(Map<String, Object> r, Object within) {
    Object container = T(within) ? within : r;
    Object lang = or(r.get("language"), container instanceof Map ? get(container, "language") : null);
    Map<Object, Object> codes = new LinkedHashMap<>();
    for (Map<String, Object> c : allCodings(r)) {
      if (!T(ownDisplay(c, lang))) {
        Object d = display(c.get("system"), c.get("code"));
        if (T(d)) {
          codes.put(c.get("code"), d);
        }
      }
    }
    Object name = langText(r, "name");
    if (name == null && r.get("deviceName") instanceof List) {
      for (Object d : L(r.get("deviceName"))) {
        if (d instanceof Map && get(d, "name") instanceof String) {
          name = get(d, "name");
          break;
        }
      }
    }
    Object title = null;
    for (Object c : asListOf(r.get("content"))) {
      if (c instanceof Map && get(c, "attachment") instanceof Map && T(get(get(c, "attachment"), "title"))) {
        title = get(get(c, "attachment"), "title");
        break;
      }
    }
    if (r.get("title") instanceof String) {
      return s(langText(r, "title"));
    }
    if (name instanceof String) {
      return (String) name;
    }
    if (name instanceof List && !L(name).isEmpty()) {
      Object n0 = L(name).get(0);
      Object label = null;
      for (String k : List.of("productName", "name")) {
        if (n0 instanceof Map && get(n0, k) instanceof String) {
          label = get(n0, k);
          break;
        }
      }
      if (T(label) || T(fmt(n0))) {
        return T(label) ? (String) label : fmt(n0);
      }
    }
    if (T(title)) {
      return str(title);
    }
    if (eq(r.get("resourceType"), "Binary")) {
      String a = attachmentText(r);
      return T(a) ? a : null;
    }
    List<String> keys = new ArrayList<>();
    if (List.of("DeviceUseStatement", "DeviceUsage", "DeviceDispense", "DeviceAssociation").contains(r.get("resourceType"))) {
      keys.add("device");
    }
    keys.addAll(DESCRIBE_KEYS.subList(0, WHAT_KEYS));
    String kind = r.get("resourceType") instanceof String ? humanize((String) r.get("resourceType")) : "";
    Object[] bare = null;
    int desc = keys.indexOf("description");
    for (int i = 0; i < keys.size(); i++) {
      String k = keys.get(i);
      Object v = first(r, k);
      if (!(v instanceof Map || v instanceof List || k.equals("description") && v instanceof String)) {
        continue;
      }
      if (bare != null && List.of("type", "class", "category").contains(k)) {
        // a code without a display tells records apart better than a category they all share: named by the profile that pins it, else as is
        String named = codeProfile(r, (String) bare[0], M(bare[1]));
        return T(named) ? named : strip(kind + " " + str(get(bare[1], "code")));
      }
      String p = part(v, codes, container);
      if (T(p)) {
        return p;
      }
      if (bare == null && i < desc) {
        List<Map<String, Object>> cs = codingsIn(v);
        bare = cs.isEmpty() ? null : new Object[] {k, cs.get(0)};
      }
    }
    String w;
    for (Object x : asListOf(r.get("identifier"))) {
      if (x instanceof Map && get(x, "value") instanceof String && match("urn:|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-|[0-9a-fA-F]{32,}$", (String) get(x, "value")) == null) {
        if (T(get(x, "value"))) {
          return strip(kind + " " + get(x, "value"));
        }
        break;
      }
    }
    // described by who it is about or who holds it, so say what it is too
    List<String> rest = DESCRIBE_KEYS.subList(WHAT_KEYS, DESCRIBE_KEYS.size());
    w = what(r, rest, codes, container);
    if (T(w)) {
      return T(kind) ? kind + " (" + w + ")" : w;
    }
    return null;
  }

  private static String s(Object o) {
    return o == null ? null : o instanceof String ? (String) o : str(o);
  }

  /** The title of a profile the resource claims, or the guide lists it as an example of, that pins its code at key to c, as one made for that code names it. */
  String codeProfile(Map<String, Object> r, String key, Map<String, Object> c) {
    exampleFor("");
    String ref = refOf(r);
    List<Object> urls = new ArrayList<>(asList(get(or(r.get("meta"), new LinkedHashMap<>()), "profile")));
    for (Map.Entry<String, List<Object[]>> en : claims.entrySet()) {
      if (en.getValue().stream().anyMatch(x -> eq(x[1], ref))) {
        urls.add(en.getKey());
      }
    }
    for (Object url : urls) {
      Map<String, Object> sd = url instanceof String ? sdByUrl(split((String) url, "|").get(0)) : null;
      String at = str(get(or(sd, new LinkedHashMap<>()), "type")) + "." + key;
      for (Map<String, Object> e : elements(or(sd, new LinkedHashMap<>()), "snapshot")) {
        String path = str(e.get("path"));
        Object fv = path.equals(at) || path.startsWith(at + ".") ? fixedValue(e) : null;
        if (eq(fv, c.get("code")) && path.endsWith(".code")
          || codingsIn(fv).stream().anyMatch(x -> eq(x.get("code"), c.get("code")) && eq(x.get("system"), c.get("system")))) {
          return sdTitle(sd);
        }
      }
    }
    return null;
  }

  String canonical(Object url) {
    if (canon == null) {
      canon = new HashMap<>();
      Map<Object, Map<String, Object>> heldCanon = new HashMap<>();
      for (Path f : glob(out, "*-*.json")) {
        Object r;
        try {
          r = load(f);
        } catch (ValueError e) {
          continue;
        }
        if (r instanceof Map && get(r, "url") instanceof String && has(r, "id") && has(r, "resourceType") && canonWins(M(r), heldCanon.get(get(r, "url")))) {
          heldCanon.put(get(r, "url"), M(r));
          canon.put(get(r, "url"), str(get(r, "resourceType")) + "/" + str(get(r, "id")));
        }
      }
    }
    return url instanceof String ? canon.get(split((String) url, "|").get(0)) : null;
  }

  Map<String, Path> packages() {
    if (pkgs == null) {
      pkgs = new LinkedHashMap<>();
      inPkg = new HashMap<>();
      pkgCopies = new HashMap<>();
      String fv = str(asListOf(or(ig.get("fhirVersion"), pkg.get("fhirVersions"), pkg.get("fhirVersion"), "5.0.0")).get(0));
      String core = Map.of("3.0", "r3", "4.0", "r4", "4.3", "r4b", "5.0", "r5", "6.0", "r6").getOrDefault(head(fv, 3), "r5");
      List<Path> local = new ArrayList<>(glob(out, "ValueSet-*.json"));
      local.addAll(glob(out, "CodeSystem-*.json"));
      Map<String, Map<String, Object>> heldPkg = new HashMap<>();
      for (Path f : local) {
        Object r;
        try {
          r = load(f);
        } catch (ValueError e) {
          continue;
        }
        if (T(get(r, "url")) && canonWins(M(r), heldPkg.get(str(get(r, "url"))))) {
          heldPkg.put(str(get(r, "url")), M(r));
          pkgs.put(str(get(r, "url")), f);
        }
      }
      own = new LinkedHashMap<>(pkgs);
      // the IG's dependsOn, then package.json's (a package may have no IG resource, or a stale one), then theirs in turn
      Map<String, List<String>> direct = new LinkedHashMap<>();
      for (Object d : list(ig, "dependsOn")) {
        if (T(get(d, "packageId"))) {
          direct.computeIfAbsent(str(get(d, "packageId")), k -> new ArrayList<>()).add(str(or(get(d, "version"), "")));
        }
      }
      for (Map.Entry<String, Object> d : Profile.mapOr(pkg.get("dependencies")).entrySet()) {
        direct.computeIfAbsent(d.getKey(), k -> new ArrayList<>()).add(str(or(d.getValue(), "")));
      }
      Set<String> depIds = new HashSet<>();
      Object self = pkg.get("name");
      List<String> dirs = new ArrayList<>();
      for (Path d : packageDirs) {
        dirs.add(d.toString());
      }
      Path corePath = findPackage("hl7.fhir." + core + ".core", List.of(fv), false);
      if (corePath == null) {
        // the exact core release may not be published (STU3 profiles say 3.0.1, the package is 3.0.2)
        List<Path> near = new ArrayList<>();
        for (Path d : packageDirs) {
          for (Path x : glob(d, "hl7.fhir." + core + ".core#" + head(fv, 3) + ".*")) {
            if (Files.isDirectory(x.resolve("package"))) {
              near.add(x);
            }
          }
        }
        near.sort((a, b) -> semverCompare(split(a.getFileName().toString(), "#").get(1), split(b.getFileName().toString(), "#").get(1)));
        corePath = near.isEmpty() ? null : near.get(near.size() - 1).resolve("package");
      }
      if (corePath != null) {
        corePkg = corePath;
      } else {
        warn("package hl7.fhir." + core + ".core#" + fv + " not found in " + String.join(", ", dirs) + "; its value sets show by name only");
      }
      List<Object[]> queue = new ArrayList<>();
      Set<List<String>> seenDeps = new HashSet<>();
      for (Map.Entry<String, List<String>> d : direct.entrySet()) {
        if (!d.getKey().equals(self)) {
          queue.add(new Object[] {d.getKey(), d.getValue(), true});
          seenDeps.add(List.of(d.getKey(), d.getValue().get(0)));
        }
      }
      List<Path> found = new ArrayList<>();
      if (corePath != null) {
        found.add(corePath);
      }
      List<String> missing = new ArrayList<>();
      while (!queue.isEmpty()) {
        Object[] q = queue.remove(0);
        String pid = (String) q[0];
        List<String> vers = (List<String>) q[1];
        boolean top = (Boolean) q[2];
        if (fullmatch("hl7\\.fhir\\.r\\d+b?\\.(core|examples)", pid)) {
          continue;
        }
        Path p = findPackage(pid, vers, !depIds.contains(pid));
        if (p == null && top) {
          warn("package " + pid + "#" + (vers.get(0).isEmpty() ? "any version" : vers.get(0)) + " not found in " + String.join(", ", dirs)
            + "; its value sets show by name only");
        } else if (p == null && !depIds.contains(pid)) {
          missing.add(pid + "#" + vers.get(0));
        }
        if (p == null || found.contains(p)) {
          continue;
        }
        Map<String, Object> meta = Files.exists(p.resolve("package.json")) ? M(load(p.resolve("package.json"))) : new LinkedHashMap<>();
        if (!top) {
          boolean same = false;
          for (Object v : asList(or(meta.get("fhirVersions"), fv))) {
            same = same || head(str(v), 3).equals(head(fv, 3));
          }
          if (!same) {
            continue;
          }
        }
        found.add(p);
        depPkgs.add(p);
        depIds.add(pid);
        for (Map.Entry<String, Object> d : Profile.mapOr(meta.get("dependencies")).entrySet()) {
          List<String> key = List.of(d.getKey(), str(d.getValue()));
          if (!d.getKey().equals(self) && !seenDeps.contains(key)) {
            seenDeps.add(key);
            queue.add(new Object[] {d.getKey(), List.of(str(d.getValue())), false});
          }
        }
      }
      if (!missing.isEmpty()) {
        warn(missing.size() + " indirect dependencies not found, their value sets show by name only: " + String.join(", ", missing));
      }
      for (Path p : found) {
        Path idx = p.resolve(".index.json");
        List<Object[]> files = new ArrayList<>();
        if (Files.exists(idx)) {
          for (Object e : list(load(idx), "files")) {
            files.add(new Object[] {get(e, "resourceType"), get(e, "url"), get(e, "filename"), get(e, "version")});
          }
        } else {
          for (Path f : glob(p, "*.json")) {
            Object r;
            try {
              r = load(f);
            } catch (ValueError e) {
              continue;
            }
            files.add(new Object[] {get(r, "resourceType"), get(r, "url"), f.getFileName().toString(), get(r, "version")});
          }
        }
        for (Object[] x : files) {
          if (x[0] != null && List.of("ValueSet", "CodeSystem", "StructureDefinition").contains(x[0]) && T(x[1]) && x[2] != null) {
            String url = str(x[1]);
            Path file = p.resolve(str(x[2]));
            pkgs.putIfAbsent(url, file);
            inPkg.computeIfAbsent(p, k -> new LinkedHashMap<>()).putIfAbsent(url, file);
            pkgCopies.computeIfAbsent(url, k -> new ArrayList<>()).add(file);
            if (T(x[3])) {
              pkgs.putIfAbsent(url + "|" + str(x[3]), file);
            }
          }
        }
      }
    }
    return pkgs;
  }

  /**
   * The folder of package pid at the first of versions that is cached; else at the newest version matching a .x
   * wildcard, or with near at the cached version nearest the first one asked for
   */
  Path findPackage(String pid, List<String> versions, boolean near) {
    for (String ver : versions) {
      for (Path d : packageDirs) {
        if (!ver.isEmpty() && Files.isDirectory(d.resolve(pid + "#" + ver).resolve("package"))) {
          return d.resolve(pid + "#" + ver).resolve("package");
        }
      }
    }
    Map<String, Path> byVersion = new LinkedHashMap<>();
    for (Path d : packageDirs) {
      for (Path x : glob(d, pid + "#*")) {
        if (Files.isDirectory(x.resolve("package"))) {
          byVersion.put(partition(x.getFileName().toString(), "#")[2], x.resolve("package"));
        }
      }
    }
    List<String> cached = new ArrayList<>(byVersion.keySet());
    cached.sort(Fhir::semverCompare);
    String ver = versions.isEmpty() ? "" : versions.get(0);
    Path wild = null;
    for (String v : cached) {
      if (ver.endsWith(".x") && v.startsWith(ver.substring(0, ver.length() - 1))) {
        wild = byVersion.get(v);
      }
    }
    if (wild != null || cached.isEmpty()) {
      return wild;
    }
    if (!search("^\\d", ver)) {
      return byVersion.get(cached.get(cached.size() - 1));
    }
    if (!near) {
      return null;
    }
    String v = cached.get(cached.size() - 1);
    for (String c : cached) {
      if (semverCompare(c, ver) >= 0) {
        v = c;
        break;
      }
    }
    warn("package " + pid + "#" + ver + " not found, using " + pid + "#" + v + " instead");
    return byVersion.get(v);
  }

  Object display(Object system, Object code) {
    if (!csCache.containsKey(system)) {
      Map<Object, Object> m = new LinkedHashMap<>();
      csCache.put(system, m);
      if (localCs == null) {
        localCs = new HashMap<>();
        supplements = new HashMap<>();
        Map<Object, Map<String, Object>> heldCs = new HashMap<>();
        for (Path f : glob(out, "CodeSystem-*.json")) {
          Map<String, Object> cs = M(load(f));
          if (eq(cs.get("content"), "supplement") && cs.get("supplements") instanceof String) {
            if (sameLang(get(cs, "language", "en"), LANG.get())) {
              supplements.computeIfAbsent(split((String) cs.get("supplements"), "|").get(0), k -> new ArrayList<>()).add(cs);
            }
          } else if (canonWins(cs, heldCs.get(cs.get("url")))) {
            heldCs.put(cs.get("url"), cs);
            localCs.put(cs.get("url"), f);
          }
        }
      }
      Path f = localCs.get(system);
      if (f == null) {
        f = csFile(dict("system", system), null);
      }
      if (f == null) {
        f = packages().get(system);
      }
      if (f != null) {
        Map<String, Object> cs = M(load(f));
        m = new LinkedHashMap<>();
        for (Map<String, Object> c : flattenConcepts(get(cs, "concept", new ArrayList<>()))) {
          if (c.containsKey("code")) {
            m.put(c.get("code"), langDisplay(c, cs));
          }
        }
        csCache.put(system, m);
        if (eq(cs.get("content"), "complete")) {
          int n = 0;
          for (Map<String, Object> c : flattenConcepts(get(cs, "concept", new ArrayList<>()))) {
            if (c.containsKey("code") && !unusable(c)) {
              n++;
            }
          }
          completeCache.put(system, n);
        }
        if (!sameLang(or(cs.get("language"), "en"), LANG.get())) {
          Set<Object> en = new HashSet<>();
          for (Map<String, Object> c : flattenConcepts(get(cs, "concept", new ArrayList<>()))) {
            if (c.containsKey("code") && !eq(langDisplay(c, cs), c.get("display"))) {
              en.add(c.get("code"));
            }
          }
          langCache.put(system, en);
        }
        if (!localCs.containsKey(system)) {
          for (Path other : pkgCopies.getOrDefault(system, List.of())) {
            if (!other.equals(f)) {
              Map<String, Object> oc = M(load(other));
              if (sameLang(or(oc.get("language"), "en"), LANG.get())) {
                for (Map<String, Object> c : flattenConcepts(get(oc, "concept", new ArrayList<>()))) {
                  if (c.containsKey("code")) {
                    m.putIfAbsent(c.get("code"), langDisplay(c, oc));
                  }
                }
              }
            }
          }
        }
      } else if (eq(system, "urn:ietf:bcp:47") && packages().get("http://hl7.org/fhir/ValueSet/languages") != null) {
        Map<String, Object> vs = M(load(packages().get("http://hl7.org/fhir/ValueSet/languages")));
        m = new LinkedHashMap<>();
        for (Object i : list(get(vs, "compose", new LinkedHashMap<>()), "include")) {
          for (Object c : list(i, "concept")) {
            m.put(get(c, "code"), langDisplay(c, vs));
          }
        }
        csCache.put(system, m);
      }
      for (Map<String, Object> cs : supplements.getOrDefault(system, List.of())) {
        for (Map<String, Object> c : flattenConcepts(get(cs, "concept", new ArrayList<>()))) {
          if (T(c.get("code")) && T(c.get("display")) && !T(m.get(c.get("code")))) {
            m.put(c.get("code"), c.get("display"));
          }
        }
      }
    }
    if (examples == null) {
      exampleFor("");
    }
    K key = new K(system, code);
    if (knownRank.getOrDefault(key, 3) <= 1 && !hasLang(system, code)) {
      return known.get(key);
    }
    Object hit = or(csCache.get(system).get(code), known.get(key), seen.get(key), vsDisplay(system, code));
    hit = T(hit) ? hit : moreDisplay(system, code);
    return T(hit) ? hit : seenOther.get(key);
  }

  private final Map<Object, Map<Object, Object>> parents = new HashMap<>();

  /** The code of a concept's parent in its code system, nested or named by a parent or subsumedBy property; null when unknown. */
  Object parentCode(Object system, Object code) {
    if (!parents.containsKey(system)) {
      Path f = T(system) ? csFile(dict("system", system), null) : null;
      Object concepts = f != null ? get(load(f), "concept", new ArrayList<>()) : new ArrayList<>();
      Map<Object, Object> up = new HashMap<>();
      nestUp(concepts, null, up);
      for (Map<String, Object> c : flattenConcepts(concepts)) {
        for (Object pr : list(c, "property")) {
          if (in(get(pr, "code"), List.of("parent", "subsumedBy")) && T(get(pr, "valueCode")) && c.containsKey("code")) {
            up.putIfAbsent(c.get("code"), get(pr, "valueCode"));
          }
        }
      }
      parents.put(system, up);
    }
    return parents.get(system).get(code);
  }

  private static void nestUp(Object concepts, Object parent, Map<Object, Object> up) {
    for (Map<String, Object> c : maps(concepts)) {
      if (T(parent) && c.containsKey("code")) {
        up.putIfAbsent(c.get("code"), parent);
      }
      nestUp(get(c, "concept", new ArrayList<>()), c.get("code"), up);
    }
  }

  /**
   * Display of a code that no code system or value set of the guide's packages gives, from other local sources: the codings the guide's and its
   * dependencies' profiles fix, the dependencies' examples, the same value sets in the other cached versions of their packages, and the base
   * specification's own expansions. No terminology server is asked.
   */
  Object moreDisplay(Object system, Object code) {
    if (eq(system, "http://unitsofmeasure.org") && code instanceof String) {
      String t = unitText((String) code);
      return !t.isEmpty() && !t.equals(code) ? t : null;
    }
    if (!T(system) || !T(code)) {
      return null;
    }
    if (more == null) {
      more = new HashMap<>();
      packages();
      for (Map<String, Object> sd : sds.values()) {
        moreProfile(sd);
      }
      List<Map<String, Object>> untagged = new ArrayList<>();
      for (Path pkg : depPkgs) {
        Path idx = pkg.resolve(".index.json");
        for (Object e : Files.exists(idx) ? list(load(idx), "files") : List.of()) {
          if (!eq(get(e, "resourceType"), "StructureDefinition")) {
            continue;
          }
          try {
            moreProfile(M(load(pkg.resolve(str(get(e, "filename"))))));
          } catch (ValueError | FHIRException e2) {
            continue;
          }
        }
        for (Object[] x : exampleFiles(pkg)) {
          Object r;
          try {
            r = load((Path) x[2]);
          } catch (ValueError | FHIRException e2) {
            continue;
          }
          for (Map<String, Object> c : allCodings(r)) {
            // an example that does not say its language may well be in its package's own: its displays come last
            if (T(ownDisplay(c, get(r, "language"))) && T(get(r, "language"))) {
              moreAdd(c, new LinkedHashMap<>());
            } else if (T(ownDisplay(c, get(r, "language")))) {
              untagged.add(c);
            }
          }
        }
      }
      // the value sets that list codes without displays, in the versions of their packages other than the one used
      vsDisplay("", "");
      Set<Path> used = new HashSet<>();
      for (Path p : depPkgs) {
        used.add(real(p));
      }
      for (Map.Entry<String, Set<Object>> en : bareVs.entrySet()) {
        List<Path> others = new ArrayList<>();
        for (Path d : packageDirs) {
          for (Path x : glob(d, en.getKey() + "#*")) {
            Path pk = x.resolve("package");
            if (Files.isDirectory(pk) && !used.contains(real(pk))) {
              others.add(pk);
            }
          }
        }
        others.sort((a, b) -> semverCompare(split(b.getParent().getFileName().toString(), "#").get(1), split(a.getParent().getFileName().toString(), "#").get(1)));
        for (Path pk : others) {
          Path idx = pk.resolve(".index.json");
          for (Object e : Files.exists(idx) ? list(load(idx), "files") : List.of()) {
            if (!eq(get(e, "resourceType"), "ValueSet") || !en.getValue().contains(get(e, "url"))) {
              continue;
            }
            Object r;
            try {
              r = load(pk.resolve(str(get(e, "filename"))));
            } catch (ValueError | FHIRException e2) {
              continue;
            }
            for (Object inc : list(get(r, "compose", new LinkedHashMap<>()), "include")) {
              for (Object c : list(inc, "concept")) {
                if (has(c, "code") && T(get(inc, "system"))) {
                  Map<String, Object> cc = new LinkedHashMap<>(M(c));
                  cc.put("system", get(inc, "system"));
                  moreAdd(cc, r);
                }
              }
            }
          }
        }
      }
      // the expansions of the base specification's value sets, published in its examples package; the guide's FHIR release first
      String rel = corePkg != null ? split(split(corePkg.getParent().getFileName().toString(), "#").get(0), ".").get(2) : "";
      List<Path> found = new ArrayList<>();
      for (Path d : packageDirs) {
        for (Path x : glob(d, "hl7.fhir.r*.examples#*")) {
          Path f = x.resolve("package").resolve("Bundle-valueset-expansions.json");
          if (Files.isRegularFile(f)) {
            found.add(f);
          }
        }
      }
      found.sort((a, b) -> {
        String na = a.getParent().getParent().getFileName().toString();
        String nb = b.getParent().getParent().getFileName().toString();
        int c = Boolean.compare(split(split(nb, "#").get(0), ".").get(2).equals(rel), split(split(na, "#").get(0), ".").get(2).equals(rel));
        return c != 0 ? c : semverCompare(split(nb, "#").get(1), split(na, "#").get(1));
      });
      for (Path f : found) {
        Object bundle;
        try {
          bundle = load(f);
        } catch (ValueError | FHIRException e2) {
          continue;
        }
        for (Object e : list(bundle, "entry")) {
          Object vs = or(get(e, "resource"), new LinkedHashMap<>());
          for (Map<String, Object> c : flattenContains(list(get(vs, "expansion", new LinkedHashMap<>()), "contains"))) {
            if (T(c.get("code")) && T(c.get("system"))) {
              moreAdd(c, vs);
            }
          }
        }
      }
      // the codes the base specification's own value sets list, such as device types from ISO/IEEE 11073
      for (Path f : corePkg != null ? glob(corePkg, "ValueSet-*.json") : List.<Path>of()) {
        Object vs;
        try {
          vs = load(f);
        } catch (ValueError e2) {
          continue;
        }
        for (Object inc : list(get(vs, "compose", new LinkedHashMap<>()), "include")) {
          for (Object c : list(inc, "concept")) {
            if (has(c, "code") && get(inc, "system") instanceof String) {
              Map<String, Object> cc = new LinkedHashMap<>(M(c));
              cc.put("system", get(inc, "system"));
              moreAdd(cc, vs);
            }
          }
        }
      }
      for (Map<String, Object> c : untagged) {
        moreAdd(c, new LinkedHashMap<>());
      }
    }
    return more.get(new K(split(str(system), "|").get(0), code));
  }

  private static Path real(Path p) {
    try {
      return p.toRealPath();
    } catch (IOException e) {
      return p.toAbsolutePath().normalize();
    }
  }

  private void moreAdd(Map<String, Object> c, Object res) {
    Object d = or(langDisplay(c, res), designated(c));
    if (d instanceof String && !strip((String) d).isEmpty() && !d.equals(c.get("code")) && !foreignScript((String) d)) {
      more.putIfAbsent(new K(split(str(c.get("system")), "|").get(0), c.get("code")), d);
    }
  }

  private void moreProfile(Map<String, Object> sd) {
    List<Object> els = asList(or(get(get(sd, "snapshot", new LinkedHashMap<>()), "element"), get(get(sd, "differential", new LinkedHashMap<>()), "element"), new ArrayList<>()));
    Map<Object, Object> parts = new HashMap<>();
    for (Object e : els) {
      for (Map.Entry<String, Object> kv : M(e).entrySet()) {
        if (kv.getKey().startsWith("fixed") || kv.getKey().startsWith("pattern")) {
          parts.put(get(e, "id"), kv.getValue());
        }
      }
    }
    for (Object e : els) {
      for (Map.Entry<String, Object> kv : M(e).entrySet()) {
        if (kv.getKey().startsWith("fixed") || kv.getKey().startsWith("pattern")) {
          for (Map<String, Object> c : allCodings(kv.getValue())) {
            moreAdd(c, sd);
          }
        }
      }
      // a Coding fixed part by part: .system, .code and .display
      String eid = str(or(get(e, "id"), ""));
      if (eid.endsWith(".code") && parts.get(eid) instanceof String) {
        String stem = eid.substring(0, eid.length() - 5);
        if (parts.get(stem + ".system") instanceof String) {
          moreAdd(dict("system", parts.get(stem + ".system"), "code", parts.get(eid), "display", parts.get(stem + ".display")), sd);
        }
      }
    }
  }

  /** Display a value set of the guide or its dependencies gives a code it lists, for code systems no package holds. */
  Object vsDisplay(Object system, Object code) {
    if (vsConcepts == null) {
      vsConcepts = new HashMap<>();
      packages();
      bareVs = new LinkedHashMap<>();
      // a value set that lost its canonical URL to another of the guide's (canonWins) gives displays after the others
      List<Path> files = new ArrayList<>(glob(out, "ValueSet-*.json"));
      files.sort((a, b) -> Boolean.compare(lostVs.contains(a.getFileName().toString()), lostVs.contains(b.getFileName().toString())));
      for (Path pkg : depPkgs) {
        files.addAll(glob(pkg, "ValueSet-*.json"));
      }
      for (Path f : files) {
        Object vs;
        try {
          vs = read(f);
        } catch (ValueError e) {
          continue;
        }
        List<Object[]> listed = new ArrayList<>();
        for (Object inc : list(get(vs, "compose", new LinkedHashMap<>()), "include")) {
          for (Object c : list(inc, "concept")) {
            listed.add(new Object[] {get(inc, "system"), c});
          }
        }
        boolean bare = false;
        for (Object[] x : listed) {
          if (has(x[1], "code") && !T(get(x[1], "display"))) {
            bare = true;
          }
        }
        if (T(get(vs, "url")) && bare) {
          Object pid = f.getParent().equals(out) ? pkg.get("name") : split(f.getParent().getParent().getFileName().toString(), "#").get(0);
          if (T(pid)) {
            bareVs.computeIfAbsent(str(pid), k -> new LinkedHashSet<>()).add(get(vs, "url"));
          }
        }
        for (Map<String, Object> c : flattenContains(list(get(vs, "expansion", new LinkedHashMap<>()), "contains"))) {
          listed.add(new Object[] {c.get("system"), c});
        }
        for (Object[] x : listed) {
          Object c = x[1];
          Object d = has(c, "code") ? or(langDisplay(c, vs), designated(c)) : null;
          if (T(d) && eq(x[0], "http://loinc.org") && LOINC_NAME.matcher(str(d)).lookingAt()) {
            // a LOINC fully specified name, Component:Property:Time:System:Scale:Method: its component reads best
            Matcher m = LOINC_NAME.matcher(str(d));
            m.lookingAt();
            vsConcepts.putIfAbsent(new K("loinc-name", get(c, "code")), m.group(1));
          } else if (T(d)) {
            vsConcepts.putIfAbsent(new K(x[0], get(c, "code")), d);
          }
        }
      }
    }
    if (eq(system, "http://unitsofmeasure.org")) {
      return null;
    }
    Object d = vsConcepts.get(new K(system, code));
    return T(d) ? d : eq(system, "http://loinc.org") ? vsConcepts.get(new K("loinc-name", code)) : null;
  }

  /** True when a binding's value set holds only UCUM units. */
  boolean unitsOnly(Object binding) {
    Object vs = get(or(binding, new LinkedHashMap<>()), "valueSet");
    return T(vs) && new HashSet<>(vsSystems(split(str(vs), "|").get(0))).equals(Set.of("http://unitsofmeasure.org"));
  }

  /** The usable codes, with their displays, of a complete code system the guide itself defines; None for any other. */
  Map<Object, Object> systemCodes(Object system) {
    display(system, "");
    Path f = localCs.get(system);
    Map<String, Object> cs = f != null ? M(load(f)) : new LinkedHashMap<>();
    if (!eq(cs.get("content"), "complete")) {
      return null;
    }
    Map<Object, Object> out = new LinkedHashMap<>();
    for (Map<String, Object> c : flattenConcepts(get(cs, "concept", new ArrayList<>()))) {
      if (c.containsKey("code") && !unusable(c)) {
        out.put(c.get("code"), or(display(system, c.get("code")), c.get("code")));
      }
    }
    return out;
  }

  boolean hasLang(Object system, Object code) {
    Set<Object> s = langCache.get(system);
    return s != null && s.contains(code);
  }

  Object addressVs(String part) {
    if (addressVs == null) {
      addressVs = new HashMap<>();
      for (Map<String, Object> sd : sds.values()) {
        for (Object e : list(or(sd.get("snapshot"), new LinkedHashMap<>()), "element")) {
          Object vs = get(or(get(e, "binding"), new LinkedHashMap<>()), "valueSet");
          String[] p = rpartition(str(get(e, "path", "")), ".");
          if (T(vs) && lower(p[0]).endsWith("address") && List.of("city", "district", "state", "country").contains(p[2])) {
            addressVs.putIfAbsent(p[2], vs);
          }
        }
      }
    }
    return addressVs.get(part);
  }

  List<Object> vsSystems(Object url) {
    Path f = localVs.containsKey(url) ? out.resolve("ValueSet-" + str(localVs.get(url)) + ".json") : packages().get(url);
    if (f == null || !Files.exists(f)) {
      return new ArrayList<>();
    }
    List<Object> out = new ArrayList<>();
    for (Object i : list(get(load(f), "compose", new LinkedHashMap<>()), "include")) {
      if (has(i, "system")) {
        out.add(get(i, "system"));
      }
    }
    return out;
  }

  Path csFile(Map<String, Object> inc, Path near) {
    String[] p = partition(str(or(inc.get("system"), "")), "|");
    String system = p[0];
    Object ver = or(inc.get("version"), p[2]);
    Map<String, Path> all = packages();
    Path core = system.startsWith("http://hl7.org/fhir/") ? null : corePkg;
    Path beside = near != null && !near.getParent().equals(core) ? inPkg.getOrDefault(near.getParent(), Map.of()).get(system) : null;
    Path dep = null;
    if (core != null) {
      for (Path c : pkgCopies.getOrDefault(system, List.of())) {
        if (!c.getParent().equals(core)) {
          dep = c;
          break;
        }
      }
    }
    if (T(ver) && all.get(system + "|" + str(ver)) != null) {
      return all.get(system + "|" + str(ver));
    }
    if (own.get(system) != null) {
      return own.get(system);
    }
    if (beside != null) {
      return beside;
    }
    if (dep != null) {
      return dep;
    }
    return all.get(system);
  }

  List<Object> filterCodes(Map<String, Object> inc, Path near) {
    Path csFile = csFile(inc, near);
    if (csFile == null) {
      return null;
    }
    for (Object f : list(inc, "filter")) {
      boolean hierarchy = in(get(f, "property"), List.of("concept", "code"));
      if (!in(get(f, "op"), hierarchy ? List.of("is-a", "descendent-of", "is-not-a", "=", "in") : List.of("=", "in"))) {
        return null;
      }
    }
    Map<String, Object> cs = M(load(csFile));
    if (!eq(get(cs, "content", "complete"), "complete")) {
      return null;
    }
    Map<Object, List<Object>> kids = new HashMap<>();
    nest(get(cs, "concept", new ArrayList<>()), null, kids);
    Set<Object> codes = new HashSet<>();
    List<Map<String, Object>> flat = flattenConcepts(get(cs, "concept", new ArrayList<>()));
    for (Map<String, Object> c : flat) {
      codes.add(c.get("code"));
    }
    for (Map<String, Object> c : flat) {
      for (Object pr : list(c, "property")) {
        if (in(get(pr, "code"), List.of("subsumedBy", "parent")) && T(get(pr, "valueCode"))) {
          kids.computeIfAbsent(get(pr, "valueCode"), k -> new ArrayList<>()).add(c.get("code"));
        }
      }
    }
    List<Object> out = null;
    for (Object f : list(inc, "filter")) {
      Object op = get(f, "op");
      List<Object> values = new ArrayList<>();
      if (eq(op, "in")) {
        for (String v : split(str(get(f, "value", "")), ",")) {
          values.add(strip(v));
        }
      } else {
        values.add(str(get(f, "value", "")));
      }
      List<Object> picked = new ArrayList<>();
      if (!in(get(f, "property"), List.of("concept", "code"))) {
        for (Map<String, Object> c : flat) {
          for (Object pr : list(c, "property")) {
            if (eq(get(pr, "code"), get(f, "property")) && values.contains(propertyText(M(pr)))) {
              picked.add(c.get("code"));
              break;
            }
          }
        }
      } else if (eq(op, "in")) {
        for (Object v : values) {
          if (!codes.contains(v)) {
            return null;
          }
        }
        picked = values;
      } else {
        Object top = values.get(0);
        if (!codes.contains(top)) {
          return null;
        }
        List<Object> below = new ArrayList<>();
        Set<Object> belowSet = new HashSet<>();
        List<Object> todo = new ArrayList<>(kids.getOrDefault(top, List.of()));
        while (!todo.isEmpty()) {
          Object c = todo.remove(0);
          if (!belowSet.contains(c)) {
            below.add(c);
            belowSet.add(c);
            todo.addAll(kids.getOrDefault(c, List.of()));
          }
        }
        if (!eq(op, "descendent-of")) {
          picked.add(top);
        }
        if (!eq(op, "=")) {
          picked.addAll(below);
        }
        if (eq(op, "is-not-a")) {
          picked = new ArrayList<>();
          for (Map<String, Object> c : flat) {
            if (!eq(c.get("code"), top) && !belowSet.contains(c.get("code"))) {
              picked.add(c.get("code"));
            }
          }
        }
      }
      if (out == null) {
        out = picked;
      } else {
        Set<Object> ps = new HashSet<>(picked);
        List<Object> keep = new ArrayList<>();
        for (Object c : out) {
          if (ps.contains(c)) {
            keep.add(c);
          }
        }
        out = keep;
      }
    }
    return T(out) ? out : null;
  }

  private static void nest(Object concepts, Object parent, Map<Object, List<Object>> kids) {
    for (Map<String, Object> c : maps(concepts)) {
      if (T(parent)) {
        kids.computeIfAbsent(parent, k -> new ArrayList<>()).add(c.get("code"));
      }
      nest(get(c, "concept", new ArrayList<>()), c.get("code"), kids);
    }
  }

  Set<K> coreKeys() {
    if (coreKeys == null) {
      packages();
      coreKeys = new HashSet<>();
      for (Path f : corePkg != null ? glob(corePkg, "StructureDefinition-*.json") : List.<Path>of()) {
        Object sd;
        try {
          sd = load(f);
        } catch (ValueError e) {
          continue;
        }
        if (!eq(get(sd, "derivation"), "constraint") || !eq(get(sd, "kind"), "resource")) {
          for (Object x : list(get(sd, "snapshot", get(sd, "differential", new LinkedHashMap<>())), "element")) {
            for (Object c : list(x, "constraint")) {
              coreKeys.add(new K(get(c, "key"), String.join(" ", splitWs(str(or(get(c, "expression"), ""))))));
            }
          }
        }
      }
    }
    return coreKeys;
  }

  Set<K> releaseKeys(String rtype) {
    if (!releaseKeys.containsKey(rtype)) {
      Set<K> keys = new HashSet<>();
      releaseKeys.put(rtype, keys);
      for (String rel : List.of("r3", "r4", "r4b", "r5", "r6")) {
        List<Path> found = new ArrayList<>();
        for (Path d : packageDirs) {
          for (Path x : glob(d, "hl7.fhir." + rel + ".core#*")) {
            if (Files.isRegularFile(x.resolve("package").resolve("StructureDefinition-" + rtype + ".json"))) {
              found.add(x);
            }
          }
        }
        found.sort((a, b) -> semverCompare(split(a.getFileName().toString(), "#").get(1), split(b.getFileName().toString(), "#").get(1)));
        if (!found.isEmpty()) {
          Object sd;
          try {
            sd = load(found.get(found.size() - 1).resolve("package").resolve("StructureDefinition-" + rtype + ".json"));
          } catch (ValueError e) {
            continue;
          }
          for (Object x : list(get(sd, "snapshot", new LinkedHashMap<>()), "element")) {
            for (Object c : list(x, "constraint")) {
              keys.add(new K(get(c, "key"), String.join(" ", splitWs(str(or(get(c, "expression"), "")))), get(c, "severity")));
            }
          }
        }
      }
    }
    return releaseKeys.get(rtype);
  }

  Map<String, Object> packageExpansion(Object url) {
    return packageExpansion(url, List.of());
  }

  /**
   * Expand an HL7 value set that the publisher did not, when it only lists whole code systems, codes, filters this can work out, or other such
   * value sets.
   */
  Map<String, Object> packageExpansion(Object url, List<Object> within) {
    Path f = packages().get(url);
    if (f == null || within.contains(url)) {
      return null;
    }
    Map<String, Object> vs = M(load(f));
    Map<String, Object> byName = dict("title", vs.get("title"), "name", vs.get("name"));
    List<Map<String, Object>> contains = new ArrayList<>();
    Set<K> excluded = new HashSet<>();
    boolean partial = false;
    for (Object excO : list(get(vs, "compose", new LinkedHashMap<>()), "exclude")) {
      Map<String, Object> exc = M(excO);
      List<Object> codes;
      if (T(exc.get("filter")) && !T(exc.get("concept"))) {
        codes = filterCodes(exc, f);
      } else {
        codes = new ArrayList<>();
        for (Object c : list(exc, "concept")) {
          codes.add(get(c, "code"));
        }
      }
      if (codes == null || T(exc.get("valueSet")) || !exc.containsKey("system") || codes.isEmpty()) {
        return byName;
      }
      for (Object c : codes) {
        excluded.add(new K(exc.get("system"), c));
      }
    }
    for (Object incO : list(get(vs, "compose", new LinkedHashMap<>()), "include")) {
      Map<String, Object> inc = M(incO);
      if (T(inc.get("valueSet")) && !inc.containsKey("system")) {
        // the codes all the named value sets share
        List<Object> deeper = new ArrayList<>(within);
        deeper.add(url);
        List<Map<String, Object>> parts = new ArrayList<>();
        boolean all = true;
        for (Object v : asList(inc.get("valueSet"))) {
          Map<String, Object> x = packageExpansion(v, deeper);
          all &= T(x) && x.containsKey("expansion");
          parts.add(x);
        }
        if (!all) {
          partial = true;
          continue;
        }
        for (Map<String, Object> x : parts) {
          partial |= truncated(x);
        }
        Set<K> shared = null;
        for (Map<String, Object> x : parts) {
          Set<K> ks = new HashSet<>();
          for (Object c : list(x.get("expansion"), "contains")) {
            ks.add(new K(get(c, "system"), get(c, "code")));
          }
          if (shared == null) {
            shared = ks;
          } else {
            shared.retainAll(ks);
          }
        }
        for (Object c : list(parts.get(0).get("expansion"), "contains")) {
          if (shared.contains(new K(get(c, "system"), get(c, "code")))) {
            contains.add(M(c));
          }
        }
        continue;
      }
      List<Object> picked = T(inc.get("filter")) && !T(inc.get("concept")) ? filterCodes(inc, f) : null;
      if ((T(inc.get("filter")) && picked == null) || T(inc.get("valueSet")) || !inc.containsKey("system")) {
        partial = true;
        continue;
      }
      Path csF = csFile(inc, f);
      Map<String, Object> cs = csF != null ? M(load(csF)) : new LinkedHashMap<>();
      if (!T(inc.get("concept")) && !T(inc.get("filter")) && (!T(cs) || eq(cs.get("content"), "not-present"))) {
        // the whole of a code system the packages do not hold
        partial = true;
        continue;
      }
      Map<Object, Map<String, Object>> concepts = new LinkedHashMap<>();
      for (Map<String, Object> c : flattenConcepts(get(cs, "concept", new ArrayList<>()))) {
        concepts.put(c.get("code"), c);
      }
      List<Map<String, Object>> chosen = new ArrayList<>();
      if (T(inc.get("concept"))) {
        chosen.addAll(maps(inc.get("concept")));
      } else if (picked != null) {
        for (Object x : picked) {
          if (concepts.containsKey(x)) {
            chosen.add(concepts.get(x));
          }
        }
      } else {
        chosen.addAll(concepts.values());
      }
      for (Map<String, Object> c : chosen) {
        Map<String, Object> full = concepts.getOrDefault(c.get("code"), c);
        K key = new K(inc.get("system"), c.get("code"));
        boolean abstr = unusable(full);
        Object ord = ordinal(c) != null ? ordinal(c) : ordinal(full);
        Object display = or(knownRank.getOrDefault(key, 3) <= 1 ? known.get(key) : false, langDisplay(c, vs), langDisplay(full, cs), known.get(key));
        contains.add(dict("code", c.get("code"), "system", inc.get("system"), "abstract", abstr, "ordinal", ord, "display", display));
      }
    }
    Set<K> seenCodes = new HashSet<>(excluded);
    List<Object> kept = new ArrayList<>();
    for (Map<String, Object> c : contains) {
      if (seenCodes.add(new K(c.get("system"), c.get("code")))) {
        kept.add(c);
      }
    }
    if (partial && kept.isEmpty()) {
      return byName;
    }
    if (partial) {
      return dict("title", vs.get("title"), "name", vs.get("name"), "expansion", dict("extension",
        listOf(dict("url", "http://hl7.org/fhir/StructureDefinition/valueset-unclosed", "valueBoolean", true)), "contains", kept));
    }
    return dict("title", vs.get("title"), "name", vs.get("name"), "expansion", dict("total", (long) kept.size(), "contains", kept));
  }
}
