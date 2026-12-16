package org.hl7.fhir.igtools.publisher.clinicalviews;

import static org.hl7.fhir.igtools.publisher.clinicalviews.Fhir.*;
import static org.hl7.fhir.igtools.publisher.clinicalviews.Py.*;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
import org.hl7.fhir.utilities.json.model.JsonArray;
import org.hl7.fhir.utilities.json.model.JsonObject;
import org.hl7.fhir.utilities.json.parser.JsonParser;

/**
 * Clinician-facing views of an IG's profiles: for each profile, the elements as a data table, mind map and form
 * preview, read from the publisher's output folder. Builds the data the clinical views script renders.
 */
@SuppressWarnings("unchecked")
public class ClinicalViews {

  // a view's id names its data file and is written into the page's markup
  private static final Pattern VIEW_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9.\\-_]{0,99}");
  private static final Pattern PROFILE_PAGE = Pattern.compile("StructureDefinition-([A-Za-z0-9.\\-]{1,64})\\.html");

  private final Path folder;
  private final List<Path> packageDirs = new ArrayList<>();
  private final Map<String, Object> manifest;
  private final Map<String, Object> expansions;
  private final List<String> warnings = new ArrayList<>();
  // the options of long value sets, by code file name, from every build of this guide (in any language)
  private final Map<String, List<String>> codeLists = new HashMap<>();

  /**
   * @param folder the publisher output (or temp) folder holding the StructureDefinition-*.json and other resources
   * @param packageDirs FHIR package caches to read dependency packages from
   * @param manifest the IG's package manifest (name, version, title), or null
   * @param expansions a Bundle of ValueSet expansions, or null
   */
  public ClinicalViews(File folder, List<File> packageDirs, JsonObject manifest, JsonObject expansions) {
    this.folder = folder.toPath();
    for (File f : packageDirs) {
      this.packageDirs.add(f.toPath());
    }
    this.manifest = manifest == null ? null : M(fromJson(manifest));
    this.expansions = expansions == null ? null : M(fromJson(expansions));
  }

  /** The models and meta of every view in English: {"models":[...],"meta":{...}}. */
  public JsonObject build(JsonObject config) {
    return build(config, List.of("en"), "en");
  }

  /**
   * The models and meta of every view in one language
   *
   * @param langs the guide's languages, its own first; text the configuration gives per language is picked from these
   * @param lang the language to write the views in; the guide's text is translated into it where the resources carry translations
   */
  public JsonObject build(JsonObject config, List<String> langs, String lang) {
    String was = LANG.get(), wasDefault = DEFAULT_LANG.get();
    LANG.set(lang);
    DEFAULT_LANG.set(langs.get(0));
    try {
      return buildIn(config, langs);
    } finally {
      LANG.set(was);
      DEFAULT_LANG.set(wasDefault);
    }
  }

  private JsonObject buildIn(JsonObject config, List<String> langs) {
    Map<String, Object> raw = config == null ? new LinkedHashMap<>() : M(fromJson(config));
    Map<String, Object> cfg = new LinkedHashMap<>();
    for (Map.Entry<String, Object> e : raw.entrySet()) {
      cfg.put(e.getKey(), e.getKey().equals("strings") ? e.getValue() : inLanguage(e.getValue(), langs));
    }
    Build b = new Build(folder, str(get(cfg, "titlePrefix", "")), packageDirs, manifest, expansions, warnings);
    b.codeLists = codeLists;
    List<Map<String, Object>> views = new ArrayList<>();
    java.util.Set<String> ids = new java.util.HashSet<>();
    for (Map<String, Object> v : maps(cfg, "views")) {
      String what = "The clinical view " + (v.containsKey("id") ? "'" + v.get("id") + "'" : "number " + (views.size() + 1));
      if (!(v.get("id") instanceof String id) || !VIEW_ID.matcher(id).matches()) {
        throw new FHIRException(what + " needs an id of letters, digits, '.', '-' and '_'");
      }
      if (!ids.add(id)) {
        throw new FHIRException(what + " is in the configuration twice");
      }
      if (!(v.get("profile") instanceof String)) {
        throw new FHIRException(what + " needs the id of its profile");
      }
      views.add(with(v, "featured", true, "kind", get(v, "kind", "profile")));
    }
    if (b.sds.isEmpty()) {
      b.warn("No StructureDefinition-*.json in " + folder + ": the clinical views are built from the guide's JSON output");
    }
    List<Map<String, Object>> keep = new ArrayList<>();
    for (Map<String, Object> v : views) {
      LinkedHashSet<Object> pids = new LinkedHashSet<>();
      pids.add(v.get("profile"));
      for (Object sec : list(v, "sections")) {
        if (T(get(sec, "from"))) {
          pids.add(get(sec, "from"));
        }
      }
      pids.addAll(list(v, "coverage"));
      List<String> bare = new ArrayList<>();
      for (Object pid : pids) {
        if (b.sds.containsKey(pid) && !b.sds.get(pid).containsKey("snapshot")) {
          bare.add(named(b, str(pid)));
        }
      }
      if (!bare.isEmpty()) {
        b.warn("view " + str(v.get("id")) + " is left out: " + String.join(", ", bare) + " has no snapshot (build the guide to make one)");
      } else {
        keep.add(v);
      }
    }
    java.util.Set<Object> curated = new java.util.HashSet<>();
    for (Map<String, Object> v : views) {
      curated.add(v.get("id"));
    }
    for (Map<String, Object> v : views) {
      if (!eq(v.get("kind"), "use-case")) {
        curated.add(v.get("profile"));
      }
    }
    views = keep;
    boolean auto = T(get(cfg, "autoProfiles", true));
    if (auto) {
      List<Map<String, Object>> sds = new ArrayList<>(b.sds.values());
      sds.sort((x, y) -> {
        int c = str(get(x, "type", "")).compareTo(str(get(y, "type", "")));
        return c != 0 ? c : str(or(x.get("title"), get(x, "name", ""))).compareTo(str(or(y.get("title"), get(y, "name", ""))));
      });
      List<String> bare = new ArrayList<>();
      int logical = 0;
      for (Map<String, Object> sd : sds) {
        if ((eq(sd.get("derivation"), "constraint") && eq(sd.get("kind"), "resource") || eq(sd.get("kind"), "logical")) && !T(sd.get("abstract"))
          && !curated.contains(sd.get("id"))) {
          if (sd.containsKey("snapshot")) {
            views.add(autoView(b, sd));
          } else {
            bare.add(str(sd.get("id")));
            if (eq(sd.get("kind"), "logical")) {
              logical++;
            }
          }
        }
      }
      if (!bare.isEmpty()) {
        java.util.Collections.sort(bare);
        String what = (logical == bare.size() ? "logical model" : logical > 0 ? "resource profiles and logical model" : "resource profile")
          + (bare.size() == 1 ? " has no snapshot and gets" : "s have no snapshot and get");
        StringBuilder w = new StringBuilder(bare.size() + " " + what + " no view (build the guide to make one):");
        for (String x : bare) {
          w.append("\n  ").append(named(b, x));
        }
        b.warn(w.toString());
      }
    }
    List<Object> models = new ArrayList<>();
    if (views.isEmpty() && !auto) {
      throw new FHIRException("no curated views, and automatic views are off");
    }
    for (Map<String, Object> v : views) {
      models.add(buildView(b, v, cfg.get("profiles")));
    }
    Map<String, Object> pkg = b.pkg;
    Object guide = or(cfg.get("guideName"), b.ig.get("title"), b.ig.get("name"), pkg.get("title"), packageWords(pkg.get("name"), pkg.get("description")), "this guide");
    Map<String, Object> meta = new LinkedHashMap<>();
    meta.put("title", T(cfg.get("title")) ? cfg.get("title") : sameLang(LANG.get(), "en") ? str(guide) + " clinical views" : "");
    meta.put("intro", get(cfg, "intro", ""));
    meta.put("guideName", guide);
    meta.put("languages", get(cfg, "languages", new ArrayList<>()));
    meta.put("igUrl", T(cfg.get("igUrl")) ? rstrip(str(cfg.get("igUrl")), "/") + "/" : "");
    meta.put("igVersion", or(pkg.get("version"), get(b.ig, "version", "")));
    meta.put("lang", LANG.get());
    if (T(cfg.get("strings"))) {
      meta.put("strings", cfg.get("strings"));
    }
    return (JsonObject) toJson(dict("models", models, "meta", meta));
  }

  /**
   * The files the template's clinical views read, by their path in the site: clinical-views-data/{view id}.js and
   * _data/clinicalviews.json, which names the view shown on each profile's page
   */
  public static Map<String, String> siteFiles(JsonObject data) {
    return siteFiles(data, null);
  }

  /**
   * The same, with codes as the data's meta.codes: the folder holding the code files (see codeFiles), relative to the profile pages, ending in
   * '/'; or null when there are none
   */
  public static Map<String, String> siteFiles(JsonObject data, String codes) {
    if (codes != null) {
      data = withCodes(data, codes);
    }
    Map<String, String> files = new LinkedHashMap<>();
    JsonObject profiles = new JsonObject();
    for (JsonObject m : data.getJsonObjects("models")) {
      String id = m.asString("id");
      Matcher page = PROFILE_PAGE.matcher(m.has("igPage") ? m.asString("igPage") : "");
      // a view is shown on its profile's page only, so one without such a page is not written
      if ("use-case".equals(m.asString("kind")) || !page.matches() || profiles.has(page.group(1))) {
        continue;
      }
      profiles.add(page.group(1), id);
      JsonObject one = new JsonObject();
      one.add("models", new JsonArray().add(m));
      one.add("meta", data.getJsonObject("meta"));
      files.put("clinical-views-data/" + id + ".js", script(one));
    }
    JsonObject site = new JsonObject();
    site.add("profiles", profiles);
    files.put("_data/clinicalviews.json", compose(site, true));
    return files;
  }

  /** data with meta.codes set, leaving data unchanged. */
  private static JsonObject withCodes(JsonObject data, String codes) {
    JsonObject meta = new JsonObject();
    for (org.hl7.fhir.utilities.json.model.JsonProperty p : data.getJsonObject("meta").getProperties()) {
      if (!p.getName().equals("codes")) {
        meta.add(p.getName(), p.getValue());
      }
    }
    meta.add("codes", codes);
    JsonObject out = new JsonObject();
    for (org.hl7.fhir.utilities.json.model.JsonProperty p : data.getProperties()) {
      out.add(p.getName(), p.getName().equals("meta") ? meta : p.getValue());
    }
    return out;
  }

  /**
   * The code files the forms of the given data load when a field whose value set is too long to list in the page is first used, by file name
   * ({name}.js), sorted: one per distinct list over all the data, such as each language's build of the guide. Empty when no field needs one.
   * The files go in one folder, which each data file's meta.codes names (see siteFiles).
   */
  public Map<String, String> codeFiles(List<JsonObject> datas) {
    java.util.TreeSet<String> refs = new java.util.TreeSet<>();
    for (JsonObject data : datas) {
      for (JsonObject m : data.getJsonObjects("models")) {
        for (String t : List.of("root", "all")) {
          if (m.has(t) && m.get(t) instanceof JsonObject tree) {
            codeRefs(tree, refs);
          }
        }
      }
    }
    Map<String, String> files = new LinkedHashMap<>();
    for (String ref : refs) {
      files.put(ref + ".js", codesScript(ref, codeLists.get(ref)));
    }
    return files;
  }

  private static void codeRefs(JsonObject n, Set<String> refs) {
    if (n.get("vs") instanceof JsonObject vs && vs.has("codes")) {
      refs.add(vs.asString("codes"));
    }
    if (n.get("children") instanceof JsonArray kids) {
      for (org.hl7.fhir.utilities.json.model.JsonElement c : kids.getItems()) {
        if (c instanceof JsonObject k) {
          codeRefs(k, refs);
        }
      }
    }
  }

  private static String script(JsonObject data) {
    // the data is loaded with a script tag, so a "</script>" in a string must not end it
    return "window.CV_DATA = " + compose(data, false).replace("<", "\\u003c") + ";\n";
  }

  /** Messages about what could not be read or placed, from the last build. */
  public List<String> warnings() {
    return warnings;
  }

  static Map<String, Object> autoView(Build b, Map<String, Object> sd) {
    Object t = sd.get("type");
    String typ = T(t) ? str(t) : split(str(elements(sd, "snapshot").get(0).get("path")), ".").get(0);
    if (eq(sd.get("kind"), "logical")) {
      // a logical model's type is its own address: its initials stand for it
      String title = b.sdTitle(sd);
      StringBuilder initials = new StringBuilder();
      for (String w : Py.head(findall("[^\\W\\d_]+", title), 2)) {
        initials.appendCodePoint(w.codePointAt(0));
      }
      String icon = initials.length() > 0 ? upper(initials.toString()) : "LM";
      String bare = typ.replaceAll("/+$", "");
      return dict("id", sd.get("id"), "title", title, "sub", bare.substring(bare.lastIndexOf('/') + 1), "kind", "logical", "icon", icon,
        "profile", sd.get("id"), "concept", title);
    }
    StringBuilder caps = new StringBuilder();
    typ.codePoints().forEach(cp -> {
      if (isUpper(new String(Character.toChars(cp)))) {
        caps.appendCodePoint(cp);
      }
    });
    String title = b.sdTitle(sd);
    String icon = len(caps.toString()) > 1 ? Py.head(caps.toString(), 2) : Py.head(typ, 2);
    return dict("id", sd.get("id"), "title", title, "sub", typ, "kind", "profile", "icon", icon, "profile", sd.get("id"), "concept", title);
  }

  static Map<String, Object> buildView(Build b, Map<String, Object> view, Object shared) {
    Map<String, Profile> profiles = new LinkedHashMap<>();
    java.util.function.Function<String, Map<String, Object>> config = pid -> {
      Map<String, Object> cfg = new LinkedHashMap<>(M(get(or(shared, new LinkedHashMap<>()), pid, new LinkedHashMap<>())));
      for (Map.Entry<String, Object> en : M(get(get(view, "profiles", new LinkedHashMap<>()), pid, new LinkedHashMap<>())).entrySet()) {
        String k = en.getKey();
        Object v = en.getValue();
        if (v instanceof Map && cfg.get(k) instanceof Map) {
          Map<String, Object> m = new LinkedHashMap<>(M(cfg.get(k)));
          m.putAll(M(v));
          v = m;
        } else if (v instanceof List && cfg.get(k) instanceof List) {
          List<Object> l = new ArrayList<>(L(cfg.get(k)));
          for (Object x : L(v)) {
            if (!in(x, L(cfg.get(k)))) {
              l.add(x);
            }
          }
          v = l;
        }
        cfg.put(k, v);
      }
      return cfg;
    };
    java.util.function.Function<String, Profile> prof = pid -> {
      Profile hit = profiles.get(pid);
      if (hit != null) {
        return hit;
      }
      Profile p = new Profile(b, pid, config.apply(pid), null);
      profiles.put(pid, p);
      return p;
    };
    String viewProfile = (String) view.get("profile");
    Profile main = prof.apply(viewProfile);
    Map<Id, Profile> owner = new HashMap<>();
    java.util.function.BiConsumer<Map<String, Object>, Profile> own = (n, p) -> walk(n, x -> owner.putIfAbsent(new Id(x), p));
    java.util.function.Function<Profile, List<Object>> top = p -> {
      List<Object> out = new ArrayList<>();
      String root = Profile.id(p.els.get(0));
      for (Map<String, Object> e : p.children(root)) {
        if (p.visible(e)) {
          Map<String, Object> n = p.node(Profile.id(e));
          p.pruneFx(n, new java.util.HashSet<>());
          out.add(n);
          own.accept(n, p);
          if (!T(n.get("children"))) {
            for (Map<String, Object> x : p.leafExtensions(Profile.id(e), false)) {
              p.pruneFx(x, new java.util.HashSet<>());
              out.add(x);
              own.accept(x, p);
            }
          }
        }
      }
      p.siblingLabels((List<Map<String, Object>>) (List<?>) out);
      return out;
    };
    List<Object> sections = T(view.get("sections")) ? new ArrayList<>() : top.apply(main);
    for (Map<String, Object> s : maps(view, "sections")) {
      Profile p = prof.apply(str(get(s, "from", viewProfile)));
      if (p != main && !T(s.get("element")) && !T(p.cfg.get("example"))) {
        // no linking element: an instance that references the main example, or none
        String target = main.exampleRef;
        String ref = null;
        for (String r : b.instancesOf(str(p.sd.get("url")))) {
          boolean found = false;
          if (T(target)) {
            for (String u : references(b.instance(r))) {
              Map<String, Object> x = b.findInstance(u, b.instance(r));
              if (x != null && (str(x.get("resourceType")) + "/" + str(x.get("id"))).equals(target)) {
                found = true;
                break;
              }
            }
          }
          if (found) {
            ref = r;
            break;
          }
        }
        p.example = T(ref) ? b.instance(ref) : null;
        p.exampleRef = ref;
      }
      if (p != main && T(s.get("element")) && !T(p.cfg.get("example"))) {
        // the instance the main example points to, so every section shows one consistent record
        String element = str(s.get("element"));
        List<Object> vals = T(main.example) ? main.resolve(listOf(main.example), Profile.pathSegs(element), Profile.root(element)) : new ArrayList<>();
        List<Object> refs = new ArrayList<>();
        for (Object v : vals) {
          if (v instanceof Map) {
            Object r = get(v, "reference", get(v, "valueReference"));
            refs.add(r instanceof Map ? get(r, "reference") : r);
          }
        }
        Object rtype = p.sd.get("type");
        String ref = null;
        for (Object r : refs) {
          if (!(r instanceof String)) {
            continue;
          }
          String rs = (String) r;
          boolean ok = false;
          if (rs.startsWith("#")) {
            for (Object c : asListOf(main.example.get("contained"))) {
              if (c instanceof Map && eq(get(c, "id"), rs.substring(1)) && eq(get(c, "resourceType"), rtype)) {
                ok = true;
                break;
              }
            }
          } else {
            ok = eq(get(or(b.findInstance(rs, main.example), new LinkedHashMap<>()), "resourceType"), rtype);
          }
          if (ok) {
            ref = rs;
            break;
          }
        }
        if (T(ref) && ref.startsWith("#")) {
          p.example = null;
          for (Object c : asListOf(main.example.get("contained"))) {
            if (c instanceof Map && eq(get(c, "id"), ref.substring(1))) {
              p.example = with(M(c), "contained", get(main.example, "contained", new ArrayList<>()), "language",
                or(get(c, "language"), main.example.get("language")));
              break;
            }
          }
          if (T(p.example)) {
            b.copies.put(new Id(p.example), main.example);
          }
          p.exampleRef = T(p.example) ? main.exampleRef : null;
        } else {
          p.example = T(ref) ? b.findInstance(ref, main.example) : null;
          p.exampleRef = T(p.example) ? b.refOf(p.example) : null;
        }
      }
      List<Object> nodes = new ArrayList<>();
      for (Object i : list(s, "include")) {
        Map<String, Object> n = p.node(str(i));
        own.accept(n, p);
        n.put("card", p.effectiveCard(str(i), !T(s.get("from")) && s.get("element") != null ? str(s.get("element")) : null));
        if (T(s.get("hoist")) && eq(n.get("type"), "group") && T(n.get("children"))) {
          nodes.addAll(L(n.get("children")));
        } else {
          nodes.add(n);
        }
      }
      Object anchorO = s.get("element");
      if (!T(anchorO)) {
        anchorO = T(s.get("hoist")) && list(s, "include").size() == 1 ? list(s, "include").get(0) : null;
      }
      Map<String, Object> sec;
      Profile ap = null;
      if (T(anchorO)) {
        String anchor = str(anchorO);
        ap = T(s.get("element")) ? main : p;
        Map<String, Object> e = ap.byId.get(anchor);
        if (e == null) {
          throw new FHIRException(anchor + " is not an element of " + ap.pid);
        }
        ap.used.add(anchor);
        sec = new LinkedHashMap<>();
        sec.put("label", s.get("label"));
        sec.put("type", T(s.get("link")) ? "link" : "group");
        sec.put("card", str(e.get("min")) + ".." + str(e.get("max")));
        sec.put("path", anchor);
        Object desc = s.get("desc");
        if (!T(desc)) {
          desc = ap.descs.get(anchor);
        }
        if (!T(desc)) {
          desc = plain(get(e, "short", ""));
        }
        sec.put("desc", desc);
        if (T(e.get("mustSupport"))) {
          sec.put("ms", true);
        }
        if (T(s.get("link"))) {
          LinkedHashSet<String> names = new LinkedHashSet<>();
          for (Map<String, Object> ty : maps(e, "type")) {
            for (Object t : list(ty, "targetProfile")) {
              names.add(b.titleFor(str(t)));
            }
          }
          String joined = b.targetText(new ArrayList<>(names));
          sec.put("target", !joined.isEmpty() ? joined : b.titleFor(str(p.sd.get("url"))));
        }
      } else {
        sec = dict("label", s.get("label"), "type", "group", "card", s.get("card"), "desc", get(s, "desc", ""));
      }
      if (!nodes.isEmpty()) {
        sec.put("children", nodes);
      }
      if (T(s.get("collapsed"))) {
        sec.put("collapsed", true);
      }
      for (Map<String, Object> sg : maps(s, "subgroups")) {
        List<Object> pool = (List<Object>) sec.computeIfAbsent("children", z -> new ArrayList<>());
        List<Object> moved = new ArrayList<>();
        for (Object io : list(sg, "ids")) {
          String i = str(io);
          List<Object> mine = new ArrayList<>();
          for (Object c : pool) {
            if (eq(get(c, "path"), i)) {
              mine.add(c);
            }
          }
          if (mine.isEmpty()) {
            mine.add(p.node(i));
          }
          for (Object c : mine) {
            own.accept(M(c), p);
          }
          moved.addAll(mine);
          for (Object c : pool) {
            if (str(or(get(c, "path"), "")).startsWith(i + ".")) {
              moved.add(c);
            }
          }
        }
        int first = pool.size();
        for (int k = 0; k < pool.size(); k++) {
          if (in(pool.get(k), moved)) {
            first = k;
            break;
          }
        }
        List<Object> rest = new ArrayList<>();
        for (Object c : pool) {
          if (!in(c, moved)) {
            rest.add(c);
          }
        }
        sec.put("children", rest);
        Map<String, Object> group = dict("label", sg.get("label"), "type", "group", "card", null, "desc", get(sg, "desc", ""), "children", moved);
        if (T(sg.get("collapsed"))) {
          group.put("collapsed", true);
        }
        rest.add(Math.min(first, rest.size()), group);
      }
      p.pruneFx(sec, new java.util.HashSet<>());
      owner.putIfAbsent(new Id(sec), ap != null ? ap : p);
      sections.add(sec);
    }

    // anything Must Support or mandatory at the top level that no section placed
    List<Object> leftovers = new ArrayList<>();
    List<Object> pids = new ArrayList<>();
    if (T(view.get("sections"))) {
      pids.add(viewProfile);
    }
    pids.addAll(list(view, "coverage"));
    for (Object pid : pids) {
      Profile p = prof.apply(str(pid));
      String root = Profile.id(p.els.get(0));
      for (Map<String, Object> e : p.children(root)) {
        if (p.visible(e) && !p.used.contains(Profile.id(e))) {
          Map<String, Object> n = p.node(Profile.id(e));
          leftovers.add(n);
          p.pruneFx(n, new java.util.HashSet<>());
          own.accept(n, p);
          b.warnEach(str(view.get("id")) + ": " + Profile.id(e) + " is not placed in any section; added to 'Other'");
        }
      }
    }
    if (!leftovers.isEmpty()) {
      sections.add(dict("label", "Other", "type", "group", "card", null, "desc", "Elements not yet placed in a section in views.json.", "children", leftovers));
    }

    Map<String, Object> sd = main.sd;
    Map<String, Object> model = new LinkedHashMap<>();
    for (String k : List.of("id", "title", "sub", "icon", "kind", "concept", "purpose", "use", "misuse", "keywords", "featured")) {
      if (view.containsKey(k)) {
        model.put(k, view.get(k));
      }
    }
    model.put("description", T(view.get("description")) ? view.get("description") : plain(get(sd, "description", "")));
    model.put("purpose", T(view.get("purpose")) ? view.get("purpose") : plain(get(sd, "purpose", "")));
    model.put("resource", or(view.get("resource"), sd.get("type"), main.els.get(0).get("path")));
    model.put("profile", sd.get("url"));
    model.put("version", get(sd, "version", ""));
    model.put("status", get(sd, "status", ""));
    model.put("experimental", get(sd, "experimental", false));
    model.put("publisher", get(sd, "publisher", ""));
    model.put("igPage", T(view.get("igPage")) ? view.get("igPage") : "StructureDefinition-" + str(sd.get("id")) + ".html");
    model.put("base", b.baseOf(sd));
    model.put("example", main.exampleRef);
    model.put("examplePage", b.examplePage(main.exampleRef, main.example));
    // what the example is, for readers, in place of its Type/id
    model.put("exampleName", T(main.example) ? or(clip(str(or(b.summarize(main.example, null), "")), 80), null) : null);
    model.put("root", dict("label", get(view, "rootLabel", view.get("title")), "type", "group", "card", "1..1", "children", sections));
    Profile whole = null;
    if (!eq(view.get("kind"), "use-case")) {
      // every element of the profile, for those who want more than the supported ones
      whole = new Profile(b, main.pid, config.apply(main.pid), null, true);
      whole.example = main.example;
      whole.exampleRef = main.exampleRef;
      List<Object> everything = top.apply(whole);
      if (!everything.equals(sections)) {
        Map<String, Object> all = new LinkedHashMap<>(M(model.get("root")));
        all.put("children", everything);
        model.put("all", all);
      }
    }
    if (T(view.get("steps"))) {
      model.put("steps", view.get("steps"));
    }
    if (eq(view.get("kind"), "use-case")) {
      List<Object> uses = new ArrayList<>();
      for (Map.Entry<String, Profile> en : profiles.entrySet()) {
        uses.add(listOf(b.sdTitle(en.getValue().sd), "StructureDefinition-" + en.getKey() + ".html"));
      }
      model.put("uses", uses);
      List<String> refs = new ArrayList<>();
      List<String> all = new ArrayList<>();
      all.add(main.exampleRef);
      for (Profile p : profiles.values()) {
        all.add(p.exampleRef);
      }
      for (String r : all) {
        if (T(r) && !refs.contains(r)) {
          refs.add(r);
        }
      }
      if (refs.size() > 1) {
        List<Object> exs = new ArrayList<>();
        for (String r : refs) {
          Map<String, Object> x = b.findInstance(r, main.example);
          exs.add(listOf(r, b.examplePage(r, main.example), x != null ? clip(str(or(b.summarize(x, null), "")), 80) : null));
        }
        model.put("examples", exs);
      }
    }
    List<Map<String, Object>> trees = new ArrayList<>();
    trees.add(M(model.get("root")));
    if (model.containsKey("all")) {
      trees.add(M(model.get("all")));
    }
    for (Map<String, Object> t : trees) {
      undouble(t, owner);
    }
    List<Map<K, List<Map<String, Object>>>> shown = new ArrayList<>();
    for (Map<String, Object> t : trees) {
      Map<K, List<Map<String, Object>>> sh = new HashMap<>();
      Profile w = whole;
      walk(t, n -> {
        if (T(n.get("path"))) {
          Profile o = owner.get(new Id(n));
          // the whole profile's nodes belong to its own Profile; rules are matched against the main one
          sh.computeIfAbsent(new K(new Id(o == w ? main : o), n.get("path")), z -> new ArrayList<>()).add(n);
        }
      });
      shown.add(sh);
    }
    List<Object> rules = new ArrayList<>();
    List<Profile> order = new ArrayList<>();
    order.add(main);
    for (Profile p : profiles.values()) {
      if (p != main) {
        order.add(p);
      }
    }
    for (Profile p : order) {
      String head = p == main ? "" : b.sdTitle(p.sd) + ": ";
      List<String[]> found = p.rules();
      String root = Profile.id(p.els.get(0));
      // the profile's own rules go on the overview, a field's on its row; a field rule the profile also states is shown once
      Set<String> wholeRules = new HashSet<>();
      for (String[] r : found) {
        if (r[0].equals(root)) {
          wholeRules.add(r[1]);
        }
      }
      for (String[] rule : found) {
        String eid = rule[0];
        String text = rule[1];
        if (!eid.equals(root) && wholeRules.contains(text)) {
          continue;
        }
        // the field the element is drawn in: Patient.name for Patient.name.family, an extension for its value
        String field = eid;
        while (field.chars().filter(ch -> ch == '.').count() > 1 && !search("\\.(modifierE|e)xtension:[^.]*$", field)) {
          List<Object> codes = new ArrayList<>();
          for (Map<String, Object> t : maps(p.byIdOr(rpartition(field, ".")[0]), "type")) {
            codes.add(t.get("code"));
          }
          if (codes.isEmpty() || codes.equals(List.of("BackboneElement")) || codes.equals(List.of("Element"))) {
            break;
          }
          field = rpartition(field, ".")[0];
        }
        String name;
        if (p.byId.containsKey(field)) {
          name = str(p.label(p.byId.get(field)));
        } else {
          List<String> ls = split(rpartition(field, ".")[2], ":");
          name = humanize(ls.get(ls.size() - 1));
        }
        boolean placed = false;
        for (Map<K, List<Map<String, Object>>> sh : eid.equals(root) ? List.<Map<K, List<Map<String, Object>>>>of() : shown) {
          // Key elements leave out technical elements, and their rules with them
          if (sh == shown.get(0) && p.byId.containsKey(eid) && p.technical(p.byId.get(eid))) {
            continue;
          }
          Hits hs = hits(sh, p, eid);
          if (hs.nodes().isEmpty()) {
            continue;
          }
          // a slice's rule is not shown above it, on the element it slices, where it would read as a rule on every repeat, e.g. a
          // Bundle's Observation entry rule on all its entries; a choice's type slices are the choice itself
          List<String> fsegs = split(field, ".");
          List<String> asegs = split(hs.at(), ".");
          boolean above = false;
          if (asegs.size() <= fsegs.size()) {
            for (int i = asegs.size() - 1; i < fsegs.size(); i++) {
              String sg = fsegs.get(i);
              if ((i >= asegs.size() || !sg.equals(asegs.get(i))) && sg.contains(":") && !sg.contains("[x]:")) {
                above = true;
              }
            }
          }
          if (above) {
            continue;
          }
          // a choice drawn as a group with a part per type shares its path: the rule goes on the group
          Set<Id> inner = new HashSet<>();
          for (Map<String, Object> n : hs.nodes()) {
            for (Object c : list(n, "children")) {
              if (hs.nodes().contains(c)) {
                inner.add(new Id(c));
              }
            }
          }
          String at = hs.at();
          // shown on a row above its own field, a rule says what it is about
          String note = "Rule: " + (at.equals(field) || at.startsWith(field + ".") || at.startsWith(field + ":") ? "" : name + ": ") + text;
          for (Map<String, Object> n : hs.nodes()) {
            if (inner.contains(new Id(n))) {
              continue;
            }
            placed = true;
            addRule((List<Object>) n.computeIfAbsent("values", z -> new ArrayList<>()), note);
          }
        }
        if (!placed) {
          String at = eid.equals(root) ? "" : name + ": ";
          addRule((List<Object>) (List<?>) rules, head + at + text);
        }
      }
    }
    if (!rules.isEmpty()) {
      model.put("rules", rules);
    }
    for (Map<String, Object> t : trees) {
      // only a coded field offers options, and one whose options were cut down to a few, or fixed, has no more of them to load
      walk(t, n -> {
        if (n.get("vs") instanceof Map && T(M(n.get("vs")).get("codes")) && !(T(n.get("more")) && eq(n.get("type"), "coded"))) {
          Map<String, Object> vs = new LinkedHashMap<>(M(n.get("vs")));
          vs.remove("codes");
          n.put("vs", vs);
        }
      });
    }
    int[] uid = {0};
    for (Map<String, Object> t : trees) {
      walk(t, n -> n.put("uid", str(view.get("id")) + "-" + uid[0]++));
    }
    return model;
  }

  /** JSON text of the data; the core composer writes object keys as they are, so keys holding quotes or control characters are escaped first. */
  static String compose(org.hl7.fhir.utilities.json.model.JsonElement e, boolean pretty) {
    return JsonParser.compose(escapedKeys(e), pretty);
  }

  private static org.hl7.fhir.utilities.json.model.JsonElement escapedKeys(org.hl7.fhir.utilities.json.model.JsonElement e) {
    if (e instanceof JsonObject o) {
      JsonObject out = new JsonObject();
      for (org.hl7.fhir.utilities.json.model.JsonProperty p : o.getProperties()) {
        out.add(escapeKey(p.getName()), escapedKeys(p.getValue()));
      }
      return out;
    }
    if (e instanceof JsonArray a) {
      JsonArray out = new JsonArray();
      for (org.hl7.fhir.utilities.json.model.JsonElement x : a.getItems()) {
        out.add(escapedKeys(x));
      }
      return out;
    }
    return e;
  }

  private static String escapeKey(String k) {
    StringBuilder b = new StringBuilder();
    for (char c : k.toCharArray()) {
      switch (c) {
        case '"' -> b.append("\\\"");
        case '\\' -> b.append("\\\\");
        case '\n' -> b.append("\\n");
        case '\r' -> b.append("\\r");
        case '\t' -> b.append("\\t");
        case '\b' -> b.append("\\b");
        case '\f' -> b.append("\\f");
        default -> {
          if (c < 0x20) {
            b.append(String.format("\\u%04x", (int) c));
          } else {
            b.append(c);
          }
        }
      }
    }
    return b.toString();
  }

  /** A profile's title and id, for warnings. */
  private static String named(Build b, String pid) {
    Map<String, Object> sd = b.sds.get(pid);
    Object title = or(sd.get("title"), sd.get("name"));
    return T(title) && !eq(title, pid) ? str(title) + " (" + pid + ")" : pid;
  }

  /** Adds a rule to a list once: a rule stated both as a warning and as an error is listed once, as the error. */
  static void addRule(List<Object> out, String note) {
    String weak = note + " (recommended)";
    if (out.contains(note) || note.endsWith(" (recommended)") && out.contains(note.substring(0, note.length() - 14))) {
      return;
    }
    int at = out.indexOf(weak);
    if (at >= 0) {
      out.set(at, note);
    } else {
      out.add(note);
    }
  }

  record Hits(List<Map<String, Object>> nodes, String at) {
  }

  /**
   * The nodes a rule on an element is shown at, and their element id: the element (or a choice's type slices), or else the nearest
   * shown one above it.
   */
  private static Hits hits(Map<K, List<Map<String, Object>>> shown, Profile p, String eid) {
    String cur = eid;
    while (cur.contains(".")) {
      List<String> ats = new ArrayList<>(List.of(cur));
      if (rpartition(cur, ".")[2].contains(":")) {
        ats.add(rpartition(cur, ":")[0]);
      }
      for (String at : ats) {
        List<Map<String, Object>> h = shown.get(new K(new Id(p), at));
        if (T(h)) {
          return new Hits(h, at);
        }
      }
      if (cur.endsWith("[x]")) {
        // a choice shown only as its type slices, e.g. effective[x]:effectiveDateTime
        List<Map<String, Object>> typed = new ArrayList<>();
        for (Map.Entry<K, List<Map<String, Object>>> en : shown.entrySet()) {
          String path = str(en.getKey().b());
          if (en.getKey().a().equals(new Id(p)) && path.startsWith(cur + ":") && !path.substring(cur.length()).contains(".")) {
            typed.addAll(en.getValue());
          }
        }
        if (!typed.isEmpty()) {
          return new Hits(typed, cur);
        }
      }
      cur = rpartition(cur, ".")[0];
    }
    return new Hits(new ArrayList<>(), null);
  }

  /**
   * Drops a description that repeats one shown above it or an earlier sibling's of the same element, as slices and choice types
   * inherit their element's: the part gets another text of its own, or none. One that repeats another element's beside it gets another text
   * of its own if it has one, as with Bundle.entry.request.ifNoneMatch and ifModifiedSince, both 'For managing cache currency'.
   */
  static void undouble(Map<String, Object> tree, Map<Id, Profile> owner) {
    undoubleVisit(tree, new HashSet<>(), owner);
    // a description that only names a value shown, as an identifier slice's 'Type: ...', or the value set, also after its 'Metadata:'
    walk(tree, n -> {
      if (named(n).contains(textKey(n.get("desc"))) && undoubleTexts(n, owner).stream().anyMatch(t -> eq(t.text(), n.get("desc")))) {
        n.put("desc", "");
      }
    });
    // a part of a slice that shows only its base text, as each component slice's code 'Describes what was observed', shows it once:
    // not when the element's own part shows it, else on the first slice's part only
    Map<K, List<Map<String, Object>>> cousins = new LinkedHashMap<>();
    walk(tree, n -> {
      if (T(textKey(n.get("desc")))) {
        cousins.computeIfAbsent(new K(sub(":[^.]+", "", str(or(n.get("path"), ""))), textKey(n.get("desc"))), z -> new ArrayList<>()).add(n);
      }
    });
    for (Map.Entry<K, List<Map<String, Object>>> en : cousins.entrySet()) {
      List<Map<String, Object>> ns = en.getValue();
      List<Map<String, Object>> parts = new ArrayList<>();
      for (Map<String, Object> n : ns) {
        if (rpartition(str(or(n.get("path"), "")), ".")[0].contains(":") && undoubleBase(n, owner).contains(en.getKey().b())) {
          parts.add(n);
        }
      }
      for (Map<String, Object> n : parts.subList(parts.size() == ns.size() ? 1 : 0, parts.size())) {
        n.put("desc", "");
      }
    }
  }

  private static Set<String> named(Map<String, Object> n) {
    List<Object> vs = new ArrayList<>();
    if (n.get("vs") instanceof Map) {
      vs.add(n.get("vs"));
      vs.addAll(list(n.get("vs"), "also"));
    }
    List<Object> texts = new ArrayList<>();
    for (Object x : list(n, "values")) {
      if (x instanceof String && ((String) x).contains(": ")) {
        texts.add(((String) x).split(": ", 2)[1]);
      }
    }
    for (Object v : vs) {
      texts.add(get(v, "title"));
      texts.add(sub("^\\w+:\\s*", "", str(or(get(v, "title"), ""))));
    }
    Set<String> out = new HashSet<>();
    for (Object x : texts) {
      if (x instanceof String) {
        out.add(textKey(x));
      }
    }
    return out;
  }

  /** The texts an element inherits from the base resource's element, as Bundle.entry's 'Entry in the bundle'. */
  private static Set<String> undoubleBase(Map<String, Object> n, Map<Id, Profile> owner) {
    Profile p = owner.get(new Id(n));
    Map<String, Object> e = p != null ? p.byId.get(n.get("path")) : null;
    Map<String, Object> core = T(e) && !p.types(e).equals(List.of("Extension")) ? p.coreElement(e) : null;
    Set<String> out = new HashSet<>();
    if (core != null) {
      out.add(textKey(core.get("short")));
      out.add(textKey(core.get("definition")));
    }
    out.remove("");
    return out;
  }

  /**
   * Slices of one element that all show one text show it once: on their element when it shows nothing or only its base text,
   * nowhere when it or one above shows it or when it is the base text; else on every one, not just the first. Moved or dropped,
   * each slice shows instead a text of its own that the others do not share, if it has one.
   */
  private static Set<Id> twins(Map<String, Object> n, Set<String> above, Map<Id, Profile> owner) {
    Map<String, List<Map<String, Object>>> groups = new LinkedHashMap<>();
    Set<Id> kept = new HashSet<>();
    for (Map<String, Object> c : maps(n, "children")) {
      if (rpartition(str(or(c.get("path"), "")), ".")[2].contains(":")) {
        groups.computeIfAbsent(sub(":[^.]+", "", str(c.get("path"))), z -> new ArrayList<>()).add(c);
      }
    }
    for (Map.Entry<String, List<Map<String, Object>>> en : groups.entrySet()) {
      String element = en.getKey();
      List<Map<String, Object>> said = new ArrayList<>();
      for (Map<String, Object> c : en.getValue()) {
        if (T(textKey(c.get("desc")))) {
          said.add(c);
        }
      }
      if (said.size() < 2) {
        continue;
      }
      Set<String> keys = new HashSet<>();
      boolean listed = true;
      for (Map<String, Object> c : said) {
        keys.add(textKey(c.get("desc")));
        listed &= undoubleTexts(c, owner).stream().anyMatch(t -> eq(t.text(), c.get("desc")));
      }
      if (keys.size() > 1 || !listed) {
        continue;
      }
      String key = textKey(said.get(0).get("desc"));
      Object text = said.get(0).get("desc");
      String mine = textKey(n.get("desc"));
      boolean inherited = true;
      for (Map<String, Object> c : said) {
        inherited &= undoubleBase(c, owner).contains(key);
      }
      boolean aboveThem = T(n.get("path")) && sub(":[^.]+", "", str(n.get("path"))).equals(element);
      if (above.contains(key) || key.equals(mine)) {
        // shown already
      } else if (aboveThem && (mine.isEmpty() || undoubleBase(n, owner).contains(mine) && !inherited)) {
        n.put("desc", text);
      } else if (!inherited) {
        for (Map<String, Object> c : said) {
          kept.add(new Id(c));
        }
        continue;
      }
      // each takes a text of its own that the others do not share, or none
      Set<String> seen = new HashSet<>(above);
      seen.add(textKey(n.get("desc")));
      seen.add(key);
      for (Profile.DescText t : undoubleTexts(n, owner)) {
        if (t.own()) {
          seen.add(textKey(t.text()));
        }
      }
      List<Object> alts = new ArrayList<>();
      for (Map<String, Object> c : said) {
        Set<String> skip = new HashSet<>(seen);
        skip.addAll(undoubleBase(c, owner));
        Object alt = "";
        for (Profile.DescText t : undoubleTexts(c, owner)) {
          if (t.own() && !skip.contains(textKey(t.text()))) {
            alt = t.text();
            break;
          }
        }
        alts.add(alt);
      }
      for (int i = 0; i < said.size(); i++) {
        String ak = textKey(alts.get(i));
        long count = alts.stream().filter(a -> textKey(a).equals(ak)).count();
        said.get(i).put("desc", count == 1 ? alts.get(i) : "");
        kept.add(new Id(said.get(i)));
      }
    }
    return kept;
  }

  private static List<Profile.DescText> undoubleTexts(Map<String, Object> n, Map<Id, Profile> owner) {
    Profile p = owner.get(new Id(n));
    Map<String, Object> e = p != null ? p.byId.get(n.get("path")) : null;
    return T(e) ? p.descTexts(e, n.get("label"), new ArrayList<>()) : new ArrayList<>();
  }

  private static void undoubleVisit(Map<String, Object> n, Set<String> above, Map<Id, Profile> owner) {
    Set<Id> kept = twins(n, above, owner);
    // only the descriptions this tree shows count as repeated: an element left out of it, such as a choice shown only as its
    // type slice, does not take its text from the part
    Set<String> here = new HashSet<>(above);
    String nk = textKey(n.get("desc"));
    if (!nk.isEmpty()) {
      here.add(nk);
    }
    // the parent's other texts, not to be picked instead, as a slice inherits its element's short and definition
    Set<String> inherited = new HashSet<>();
    for (Profile.DescText t : undoubleTexts(n, owner)) {
      if (t.own()) {
        inherited.add(textKey(t.text()));
      }
    }
    Map<String, Set<String>> sibs = new LinkedHashMap<>();
    for (Map<String, Object> c : maps(n, "children")) {
      String key = textKey(c.get("desc"));
      String element = sub(":[^.]+", "", str(or(c.get("path"), "")));
      List<Profile.DescText> mine = undoubleTexts(c, owner);
      boolean listedMine = false;
      for (Profile.DescText t : mine) {
        listedMine |= eq(t.text(), c.get("desc"));
      }
      if (!key.isEmpty() && !kept.contains(new Id(c)) && (mine.isEmpty() || listedMine)) {
        Set<String> same = new HashSet<>(here);
        for (Map.Entry<String, Set<String>> en : sibs.entrySet()) {
          if (en.getValue().contains(element)) {
            same.add(en.getKey());
          }
        }
        Set<String> seen = new HashSet<>(same);
        seen.addAll(inherited);
        seen.addAll(sibs.keySet());
        if (same.contains(key) || sibs.containsKey(key)) {
          Object pick = same.contains(key) ? "" : c.get("desc");
          for (Profile.DescText t : mine) {
            if (t.own() && !seen.contains(textKey(t.text()))) {
              pick = t.text();
              break;
            }
          }
          c.put("desc", pick);
        }
      }
      undoubleVisit(c, here, owner);
      String ck = textKey(c.get("desc"));
      if (!ck.isEmpty()) {
        sibs.computeIfAbsent(ck, z -> new HashSet<>()).add(element);
      }
    }
  }

  /** --output-dir DIR [--config FILE] [--packages DIR]... [--lang en,sv] -o out.json */
  public static void main(String[] args) throws Exception {
    String outputDir = "output";
    String config = null;
    String out = null;
    List<File> packages = new ArrayList<>();
    List<String> langs = List.of("en");
    for (int i = 0; i < args.length; i++) {
      switch (args[i]) {
        case "--output-dir" -> outputDir = args[++i];
        case "--config" -> config = args[++i];
        case "--packages" -> packages.add(new File(args[++i]));
        case "-o", "--out" -> out = args[++i];
        case "--lang" -> langs = List.of(args[++i].split(","));
        default -> throw new IllegalArgumentException("unknown argument " + args[i]);
      }
    }
    if (packages.isEmpty()) {
      packages.add(new File(System.getProperty("user.home"), ".fhir/packages"));
    }
    Path dir = Path.of(outputDir);
    JsonObject manifest = null;
    for (String n : List.of("package.manifest.json", "package.json")) {
      if (Files.exists(dir.resolve(n))) {
        manifest = JsonParser.parseObject(Files.readString(dir.resolve(n), StandardCharsets.UTF_8), false, true);
        break;
      }
    }
    Path exp = dir.resolve("expansions.json");
    JsonObject expansions = Files.exists(exp) ? JsonParser.parseObject(Files.readString(exp, StandardCharsets.UTF_8), false, true) : null;
    JsonObject cfg = config == null ? null : JsonParser.parseObject(Files.readString(Path.of(config), StandardCharsets.UTF_8), false, true);
    ClinicalViews cv = new ClinicalViews(dir.toFile(), packages, manifest, expansions);
    // the last of --lang en,sv is written, the first being the guide's own
    JsonObject data = cv.build(cfg, langs, langs.get(langs.size() - 1));
    for (String w : cv.warnings()) {
      System.err.println("warning: " + w);
    }
    if (out == null) {
      System.out.println(compose(data, true));
      return;
    }
    // the options of long value sets, in a folder beside the output named after it, as the standalone page has them
    Path o = Path.of(out).toAbsolutePath();
    String stem = o.getFileName().toString();
    Path codes = o.resolveSibling((stem.lastIndexOf('.') > 0 ? stem.substring(0, stem.lastIndexOf('.')) : stem) + "-codes");
    Map<String, String> files = cv.codeFiles(List.of(data));
    if (!files.isEmpty()) {
      Files.createDirectories(codes);
      data.getJsonObject("meta").add("codes", codes.getFileName() + "/");
    }
    for (Map.Entry<String, String> f : files.entrySet()) {
      Files.writeString(codes.resolve(f.getKey()), f.getValue(), StandardCharsets.UTF_8);
    }
    if (Files.isDirectory(codes)) {
      try (var old = Files.newDirectoryStream(codes, "*.js")) {
        for (Path f : old) {
          if (!files.containsKey(f.getFileName().toString())) {
            Files.delete(f);
          }
        }
      }
      try (var left = Files.list(codes)) {
        if (left.findAny().isEmpty()) {
          Files.delete(codes);
        }
      }
    }
    Files.writeString(Path.of(out), compose(data, true), StandardCharsets.UTF_8);
  }
}
