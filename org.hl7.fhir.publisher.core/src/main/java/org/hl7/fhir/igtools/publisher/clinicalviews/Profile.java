package org.hl7.fhir.igtools.publisher.clinicalviews;

import static org.hl7.fhir.igtools.publisher.clinicalviews.Fhir.*;
import static org.hl7.fhir.igtools.publisher.clinicalviews.Py.*;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.TreeSet;

import org.hl7.fhir.exceptions.FHIRException;

/** The Profile class of generate.py: turns one profile's snapshot into clinician-facing nodes. */
@SuppressWarnings("unchecked")
final class Profile {

  final Build b;
  final String pid;
  final Map<String, Object> cfg;
  final Map<String, Object> sd;
  List<Map<String, Object>> els;
  final Map<String, Map<String, Object>> byId = new LinkedHashMap<>();
  final Set<Object> diff = new LinkedHashSet<>();
  // elements the profile itself binds
  final Set<Object> diffBound = new LinkedHashSet<>();
  // and those it fixes itself, not by a pattern on the element they slice (unslicedFixes)
  final Set<Object> diffFixed = new LinkedHashSet<>();
  final Map<Object, List<String>> obligations;
  final boolean document;
  // in a profile without Must Support, what it constrains: not an element whose only change is its documentation
  final Set<Object> constrained = new LinkedHashSet<>();
  final Map<String, List<Map<String, Object>>> kids = new HashMap<>();
  final Map<String, Object> labels;
  final Map<String, Object> descs;
  final Set<Object> show;
  final Set<Object> hide;
  final Set<Object> expand;
  final Set<Object> flatten;
  final Set<Object> collapsed;
  Set<String> used = new LinkedHashSet<>();
  List<String> extStack = new ArrayList<>();
  boolean everything;
  private final Map<String, Boolean> visibleCache = new HashMap<>();
  private final Map<String, List<Frame>> framesCache = new HashMap<>();
  final boolean noMs;
  final Set<String> msUnder = new HashSet<>();
  Map<String, Object> example;
  String exampleRef;

  private static final Map<String, Object> EMPTY = java.util.Collections.unmodifiableMap(new LinkedHashMap<>());

  Profile(Build build, String pid, Map<String, Object> cfg, Map<String, Object> sdIn) {
    this(build, pid, cfg, sdIn, false);
  }

  Profile(Build build, String pid, Map<String, Object> cfg, Map<String, Object> sdIn, boolean everything) {
    this.b = build;
    this.everything = everything;
    this.pid = pid;
    this.cfg = cfg;
    this.sd = T(sdIn) ? sdIn : build.sd(pid);
    // an element with a SHALL or SHOULD obligation is supported as a Must Support one is
    this.obligations = obligations(sd);
    this.els = new ArrayList<>();
    int i = 0;
    for (Map<String, Object> e : unslicedFixes(maps(getm(sd, "snapshot"), "element"), elements(sd, "differential"))) {
      if (i++ > 0 && !T(e.get("mustSupport")) && obligations.getOrDefault(e.get("id"), List.of()).stream().anyMatch(Fhir::supporting)) {
        e = new LinkedHashMap<>(e);
        e.put("mustSupport", true);
      }
      els.add(e);
    }
    for (Map<String, Object> e : els) {
      byId.put((String) e.get("id"), e);
    }
    Map<String, Object> btype = byId.getOrDefault("Bundle.type", EMPTY);
    this.document = eq(sd.get("type"), "Bundle") && in(or(btype.get("fixedCode"), btype.get("patternCode")), List.of("document", "collection"));
    for (Map<String, Object> e : elements(sd, "differential")) {
      diff.add(e.get("id"));
      if (T(get(or(e.get("binding"), EMPTY), "valueSet"))) {
        diffBound.add(e.get("id"));
      }
      if (e.keySet().stream().anyMatch(k -> k.startsWith("fixed") || k.startsWith("pattern"))) {
        diffFixed.add(e.get("id"));
      }
      for (String k : e.keySet()) {
        String bare = k.startsWith("_") ? k.substring(1) : null;
        if (!DOC_KEYS.contains(k) && !(bare != null && DOC_KEYS.contains(bare)) && !List.of("id", "path", "sliceName").contains(k)) {
          constrained.add(e.get("id"));
          break;
        }
      }
    }
    for (Map<String, Object> e : els.subList(Math.min(1, els.size()), els.size())) {
      kids.computeIfAbsent(parentId((String) e.get("id")), k -> new ArrayList<>()).add(e);
    }
    this.labels = mapOr(cfg.get("labels"));
    this.descs = mapOr(cfg.get("descriptions"));
    this.show = new HashSet<>(list(cfg, "show"));
    this.hide = new HashSet<>(list(cfg, "hide"));
    this.expand = new HashSet<>(list(cfg, "expand"));
    Set<String> kinds = new TreeSet<>(TYPE_MAP.values());
    for (Map.Entry<String, Object> en : mapOr(cfg.get("types")).entrySet()) {
      if (!kinds.contains(en.getValue()) && !everything) {
        build.warnEach(pid + ": types " + en.getKey() + " = " + repr(en.getValue()) + " ignored; use one of " + String.join(", ", kinds));
      }
    }
    this.flatten = new HashSet<>(list(cfg, "flatten"));
    this.collapsed = new HashSet<>(list(cfg, "collapsed"));
    boolean anyMs = false;
    for (Map<String, Object> e : els) {
      if (T(e.get("mustSupport"))) {
        anyMs = true;
      }
    }
    this.noMs = !anyMs;
    for (Map<String, Object> e : els) {
      if (!(T(e.get("mustSupport")) || show.contains(e.get("id")))) {
        continue;
      }
      List<String> chain = new ArrayList<>();
      String cur = (String) e.get("id");
      while (T(cur)) {
        chain.add(cur);
        cur = parentId(cur);
      }
      boolean open = true;
      for (String a : chain) {
        if (eq(get(byId.get(a), "max"), "0")) {
          open = false;
        }
      }
      if (open) {
        msUnder.addAll(chain.subList(1, chain.size()));
      }
    }
    Object ex = or(cfg.get("example"), build.exampleFor(str(sd.get("url"))));
    Map<String, Object> claimed = T(cfg.get("example")) ? null : build.claimed(str(sd.get("url")));
    this.example = T(claimed) ? claimed : T(ex) ? build.instance(str(ex)) : null;
    this.exampleRef = T(this.example) ? str(ex) : null;
  }

  static Map<String, Object> mapOr(Object o) {
    return o instanceof Map ? M(o) : new LinkedHashMap<>();
  }

  List<Map<String, Object>> kidsOf(String id) {
    return kids.getOrDefault(id, List.of());
  }

  Map<String, Object> byIdOr(String id) {
    Map<String, Object> e = byId.get(id);
    return e == null ? EMPTY : e;
  }

  static String id(Map<String, Object> e) {
    return (String) e.get("id");
  }

  static boolean min1(Object e) {
    return num(e, "min", 0) >= 1;
  }

  static String card(Map<String, Object> e) {
    return str(e.get("min")) + ".." + str(e.get("max"));
  }

  static List<String> pathSegs(String eid) {
    List<String> s = split(eid, ".");
    return new ArrayList<>(s.subList(1, s.size()));
  }

  static String root(String eid) {
    return split(eid, ".").get(0);
  }

  /** s[:-n]. */
  static String dropLast(String s, int n) {
    return s.length() <= n ? "" : s.substring(0, s.length() - n);
  }

  // ---------- selection ----------

  /** Child elements, with the extension and modifierExtension elements replaced by their slices, the extensions after the element's own parts. */
  List<Map<String, Object>> children(String eid) {
    List<Map<String, Object>> out = new ArrayList<>();
    List<Map<String, Object>> later = new ArrayList<>();
    Set<String> done = new HashSet<>();
    for (Map<String, Object> c : kidsOf(eid)) {
      if (isSlice(id(c))) {
        continue;
      }
      if (id(c).equals(eid + ".extension") || id(c).equals(eid + ".modifierExtension")) {
        List<Map<String, Object>> found = new ArrayList<>();
        for (Map<String, Object> x : kidsOf(id(c))) {
          if (isSlice(id(x))) {
            found.add(x);
          }
        }
        if (id(c).equals(eid + ".extension")) {
          // a snapshot may list the extension element twice: its slices once
          for (Map<String, Object> x : found) {
            if (!done.contains(id(x))) {
              later.add(x);
            }
          }
          for (Map<String, Object> x : found) {
            done.add(id(x));
          }
        } else {
          out.addAll(found);
        }
      } else {
        List<String> ct = later.isEmpty() || isTech(c) ? null : types(c);
        if (ct != null && (ct.isEmpty() || ct.equals(List.of("BackboneElement")) || ct.equals(List.of("Element")))) {
          out.addAll(later);
          later = new ArrayList<>();
        }
        out.add(c);
      }
    }
    out.addAll(later);
    return out;
  }

  boolean visible(Map<String, Object> e) {
    String k = id(e);
    if (!visibleCache.containsKey(k)) {
      visibleCache.put(k, isVisible(e));
    }
    return visibleCache.get(k);
  }

  private boolean inDiff(String eid, boolean colon) {
    return inDiff(diff, eid, colon);
  }

  private static boolean inDiff(Set<Object> diff, String eid, boolean colon) {
    for (Object d : diff) {
      String s = str(d);
      if (s.equals(eid) || s.startsWith(eid + ".") || (colon && s.startsWith(eid + ":"))) {
        return true;
      }
    }
    return false;
  }

  /** An element only systems use (isTechnical), and in a document or collection Bundle an entry's link, search, request and response. */
  boolean technical(Map<String, Object> e) {
    if (isTechnical(e)) {
      return true;
    }
    List<String> p = split(str(e.get("path")), ".");
    return document && p.size() > 2 && p.get(0).equals("Bundle") && p.get(1).equals("entry") && List.of("link", "search", "request", "response").contains(p.get(2));
  }

  private boolean isVisible(Map<String, Object> e) {
    String eid = id(e);
    if (prohibited(e)) {
      return false;
    }
    if (hide.contains(eid) || isTypeMarker(byId, eid)) {
      return false;
    }
    if (show.contains(eid)) {
      return true;
    }
    // Key elements leave out what only systems use, even when supported or mandatory
    if (!everything && technical(e)) {
      boolean shown = false;
      for (Object x : show) {
        String xs = str(x);
        if (xs.equals(eid) || xs.startsWith(eid + ".") || xs.startsWith(eid + ":")) {
          shown = true;
          break;
        }
      }
      if (!shown) {
        return false;
      }
    }
    if ((T(e.get("mustSupport")) || msUnder.contains(eid)) && !List.of("extension", "modifierExtension").contains(last(eid, "."))) {
      return true;
    }
    // and All elements leave it out unless mandatory, as a Bundle entry's optional full URL
    if (everything && technical(e) && !isTech(e) && num(e, "min", 0) < 1 && !show.contains(eid)) {
      return false;
    }
    String path = (String) e.get("path");
    List<String> segs = split(path, ".");
    if (isTech(e) && !(min1(e) && segs.size() == 2 && ROOT_TECH.contains(segs.get(segs.size() - 1)))) {
      return false;
    }
    // the parts of a technical element (meta, text) shown for being mandatory are shown as in the key view
    List<String> idSegs = split(eid, ".");
    if (everything && !(idSegs.size() > 2 && ROOT_TECH.contains(split(idSegs.get(1), ":").get(0)))) {
      return true;
    }
    if (noMs && inDiff(constrained, eid, true)) {
      return true;
    }
    String root = id(els.get(0));
    if (num(e, "min", 0) < 1) {
      return false;
    }
    Map<String, Object> par = byId.get(parentId(eid));
    if (isSlice(eid) && par != null && par != els.get(0) && visible(par)) {
      return true;
    }
    // an extension slice's parent is the hidden extension element: what counts is the element it extends
    Map<String, Object> owner = par != null && isTech(par) && (str(par.get("path")).endsWith(".extension") || str(par.get("path")).endsWith(".modifierExtension"))
      ? byId.get(parentId(id(par))) : null;
    if (isSlice(eid) && owner != null && owner != els.get(0) && visible(owner)) {
      return true;
    }
    if (!isSlice(eid) && par != null && par != els.get(0)) {
      List<String> pt = types(par);
      if (pt.isEmpty() || pt.equals(List.of("BackboneElement")) || pt.equals(List.of("Element"))) {
        return visible(par);
      }
    }
    if (!isSlice(eid) && par != null && par != els.get(0) && visible(par)) {
      for (Map<String, Object> c : children(id(par))) {
        if (c != e && (show.contains(id(c)) || T(c.get("mustSupport")) || msUnder.contains(id(c)) || (noMs && inDiff(constrained, id(c), false)))) {
          return true;
        }
      }
      for (Map<String, Object> c : kidsOf(id(par))) {
        if (isSlice(id(c)) && visible(c)) {
          return true;
        }
      }
    }
    String pi = parentId(eid);
    return pi.equals(root) || pi.equals(root + ".extension") || pi.equals(root + ".modifierExtension");
  }

  String effectiveCard(String eid, String stop) {
    Map<String, Object> e = byId.get(eid);
    String card = card(e);
    String root = id(els.get(0));
    String cur = eid;
    while (true) {
      String par = parentId(cur);
      if (par.isEmpty() || par.equals(root) || par.equals(stop)) {
        return card;
      }
      if (!isSlice(cur) && byId.containsKey(par)) {
        card = combine(card, card(byId.get(par)));
      }
      cur = par;
    }
  }

  List<String> types(Map<String, Object> e) {
    Set<Object> barred = new HashSet<>();
    if (str(get(e, "id", "")).endsWith("[x]")) {
      for (Map<String, Object> k : kidsOf(str(e.get("id")))) {
        if (isSlice(id(k)) && eq(k.get("max"), "0")) {
          barred.add(get(((List<Object>) or(k.get("type"), listOf(new LinkedHashMap<>()))).get(0), "code"));
        }
      }
    }
    List<String> out = new ArrayList<>();
    for (Map<String, Object> t : maps(e, "type")) {
      String code = (String) t.get("code");
      if (code != null && !out.contains(code) && !barred.contains(code)) {
        out.add(code);
      }
    }
    return out;
  }

  boolean prohibited(Map<String, Object> e) {
    if (eq(e.get("max"), "0") || (T(e.get("type")) && types(e).isEmpty())) {
      return true;
    }
    // a type slice kept from the base profile for a type the profile no longer allows
    String eid = str(get(e, "id", ""));
    Map<String, Object> choice = isSlice(eid) && parentId(eid).endsWith("[x]") ? byId.get(parentId(eid)) : null;
    if (!T(choice) || !T(e.get("type")) || !T(choice.get("type"))) {
      return false;
    }
    Set<Object> mine = new HashSet<>();
    for (Object t : list(e, "type")) {
      mine.add(get(t, "code"));
    }
    for (Object t : list(choice, "type")) {
      if (mine.contains(get(t, "code"))) {
        return false;
      }
    }
    return true;
  }

  String exampleType(String eid) {
    String[] p = rpartition(eid, ".");
    String parent = p[0];
    String lastSeg = split(p[2], ":").get(0);
    String stem = dropLast(lastSeg, 3);
    if (T(example) && (lastSeg.equals("extension") || lastSeg.equals("modifierExtension"))) {
      parent = eid;
      stem = "value";
    } else if (!T(example) || !lastSeg.endsWith("[x]")) {
      return null;
    }
    List<Object> objs = parent.contains(".") ? resolve(listOf(example), pathSegs(parent), root(parent)) : listOf(example);
    for (Object o : objs) {
      if (!(o instanceof Map)) {
        continue;
      }
      for (String k : M(o).keySet()) {
        if (k.startsWith(stem) && isUpper(head(k.substring(stem.length()), 1))) {
          String t = k.substring(stem.length());
          String low = lower(t.substring(0, 1)) + t.substring(1);
          return TYPE_MAP.containsKey(low) || PRIMITIVES.contains(low) ? low : t;
        }
      }
    }
    return null;
  }

  // ---------- node building ----------

  Map<String, Object> node(String eid) {
    Map<String, Object> e = byId.get(eid);
    if (e == null) {
      throw new FHIRException(eid + " is not an element of " + pid);
    }
    used.add(eid);
    String anc = parentId(eid);
    while (T(anc)) {
      used.add(anc);
      anc = parentId(anc);
    }
    datatypeParts(e);
    // a drawn element shows its mandatory slices too
    List<Map<String, Object>> slices = new ArrayList<>();
    for (Map<String, Object> c : kidsOf(eid)) {
      if (isSlice(id(c)) && (visible(c) || min1(c) && !prohibited(c) && !hide.contains(id(c)))) {
        slices.add(c);
      }
    }
    List<String> rest = new ArrayList<>();
    Set<Object> taken = new HashSet<>();
    List<String> allowed = new ArrayList<>();
    boolean restMs = false;
    if (eid.endsWith("[x]")) {
      // a drawn choice shows the type slices the profile itself constrains, such as one with a pattern
      List<Map<String, Object>> kept = new ArrayList<>();
      for (Map<String, Object> c : kidsOf(eid)) {
        if (isSlice(id(c)) && (slices.contains(c) || !prohibited(c) && !hide.contains(id(c)) && inDiff(id(c), true)) && !plainTypeSlice(c, e)) {
          kept.add(c);
        }
      }
      slices = kept;
      for (Map<String, Object> c : slices) {
        for (Map<String, Object> k : maps(c, "type")) {
          taken.add(k.get("code"));
        }
      }
      // the types no slice takes, in All elements only unless the choice itself is supported with no type singled out, or the type is;
      // none when the slicing is closed (but those of hidden type slices) or a required type slice fills a choice of one
      List<Map<String, Object>> own = new ArrayList<>();
      for (Map<String, Object> c : kidsOf(eid)) {
        if (isSlice(id(c)) && !prohibited(c)) {
          own.add(c);
        }
      }
      boolean closed = eq(get(or(e.get("slicing"), EMPTY), "rules"), "closed");
      boolean full = eq(e.get("max"), "1") && own.stream().anyMatch(c -> min1(c));
      String tms = "http://hl7.org/fhir/StructureDefinition/elementdefinition-type-must-support";
      Set<Object> flagged = new HashSet<>();
      Set<Object> supportedTypes = new HashSet<>();
      for (Map<String, Object> t : maps(e, "type")) {
        for (Object x : list(t, "extension")) {
          if (eq(get(x, "url"), tms)) {
            flagged.add(t.get("code"));
            if (T(get(x, "valueBoolean"))) {
              supportedTypes.add(t.get("code"));
            }
          }
        }
      }
      Set<Object> ownTypes = new HashSet<>();
      for (Map<String, Object> c : own) {
        for (Map<String, Object> k : maps(c, "type")) {
          ownTypes.add(k.get("code"));
        }
      }
      for (String t : types(e)) {
        if (!closed || ownTypes.contains(t)) {
          allowed.add(t);
        }
      }
      for (String t : allowed) {
        if (!slices.isEmpty() && !taken.contains(t) && !full
          && (everything || T(e.get("mustSupport")) && (flagged.isEmpty() || supportedTypes.contains(t)))) {
          rest.add(t);
        }
      }
      // a type listed with them that has a type slice of its own, such as one narrowing the targets, is that slice
      List<Map<String, Object>> typed = new ArrayList<>();
      for (Map<String, Object> c : kidsOf(eid)) {
        if (isSlice(id(c)) && !slices.contains(c) && !prohibited(c) && !hide.contains(id(c)) && types(c).size() == 1 && rest.contains(types(c).get(0))
          && !plainTypeSlice(c, e)) {
          typed.add(c);
        }
      }
      if (!typed.isEmpty()) {
        List<Map<String, Object>> both = new ArrayList<>();
        for (Map<String, Object> c : kidsOf(eid)) {
          if (slices.contains(c) || typed.contains(c)) {
            both.add(c);
          }
        }
        slices = both;
        Set<String> gone = new HashSet<>();
        for (Map<String, Object> c : typed) {
          gone.add(types(c).get(0));
        }
        rest.removeIf(gone::contains);
      }
      restMs = T(e.get("mustSupport")) && (flagged.isEmpty() || rest.stream().anyMatch(supportedTypes::contains));
    }
    if (eid.endsWith("[x]") && slices.size() == 1 && rest.isEmpty()) {
      Map<String, Object> one = slices.get(0);
      Map<String, Object> n = node(id(one));
      // a required type slice makes the choice required
      n.put("card", Math.max((long) num(e, "min", 0), (long) num(one, "min", 0)) + ".." + str(e.get("max")));
      if (T(e.get("mustSupport"))) {
        n.put("ms", true);
        if (T(obligations.get(eid)) && !T(n.get("obl"))) {
          n.put("obl", new ArrayList<>(obligations.get(eid)));
        }
      }
      // the field is the choice: its own name, and in All elements the other types it allows when the slice does not rule them out
      // (Key elements shows only the supported type, so it names that type alone)
      if (!labels.containsKey(id(one)) && !labelLike(one.get("label")) && T(typeSliceLabel(rpartition(id(one), ".")[2], one))) {
        n.put("label", label(e));
      }
      if (everything && num(one, "min", 0) < 1) {
        for (String t : allowed) {
          if (!taken.contains(t)) {
            n.put("typeText", typeText(allowed));
            break;
          }
        }
      }
      if (labels.containsKey(eid)) {
        n.put("label", labels.get(eid));
      }
      return n;
    }
    if (T(e.get("contentReference")) && slices.isEmpty()) {
      for (Map<String, Object> c : kidsOf(eid)) {
        if (isSlice(id(c)) && !eq(c.get("max"), "0") && !hide.contains(id(c))) {
          slices.add(c);
        }
      }
    }
    if (T(e.get("contentReference")) && slices.isEmpty() && !anyVisible(children(eid)) && children(eid).isEmpty() && !contentParts(e)) {
      Map<String, Object> n = base(e, "text");
      List<String> cr = split(str(e.get("contentReference")), "#");
      String target = cr.get(cr.size() - 1);
      n.put("typeText", "Same structure as " + str(or(labels.get(target), humanize(last(target, ".")))));
      List<Object> vals = T(example) ? resolve(listOf(example), pathSegs(eid), root(eid)) : new ArrayList<>();
      List<String> ex = new ArrayList<>();
      for (Object v : vals) {
        if (v instanceof Map) {
          Object t = null;
          for (String k : List.of("text", "name", "title", "display")) {
            if (get(v, k) instanceof String) {
              t = langText(v, k);
              break;
            }
          }
          String fv = fmt(v);
          ex.add(T(t) ? str(t) : len(fv) <= 60 ? fv : null);
        } else {
          ex.add(fmt(v));
        }
      }
      List<String> some = new ArrayList<>();
      for (String x : ex) {
        if (T(x)) {
          some.add(x);
        }
      }
      if (!some.isEmpty()) {
        n.put("ex", listing(dedupe(some)));
      }
      return n;
    }
    List<String> types = types(e);
    if (eid.endsWith("[x]") || isSlice(eid) && parentId(eid).endsWith("[x]")) {
      // a choice or type slice whose types hold no code has no binding, and a type slice carries the choice's binding when it has none
      if (!bindable(types)) {
        e = with(e, "binding", null);
      } else if (isSlice(eid)) {
        e = with(e, "binding", typeBinding(byIdOr(parentId(eid)), e));
      }
    }
    List<Map<String, Object>> sub = types.equals(List.of("Extension")) && slices.isEmpty() ? complexExtension(e) : null;
    List<Map<String, Object>> inline = new ArrayList<>();
    for (Map<String, Object> x : kidsOf(eid + ".extension")) {
      if (isSlice(id(x)) && !eq(x.get("max"), "0")) {
        inline.add(x);
      }
    }
    Map<String, Object> vx = byId.get(eid + ".value[x]");
    boolean openValue = false;
    if (vx != null && list(vx, "type").size() > 10) {
      boolean typed = false;
      for (Map<String, Object> x : els) {
        if (id(x).startsWith(eid + ".value[x]:")) {
          typed = true;
          break;
        }
      }
      if (!typed) {
        for (Map<String, Object> x : inline) {
          if (min1(x)) {
            openValue = true;
            break;
          }
        }
      }
    }
    if (types.equals(List.of("Extension")) && !T(sub) && !inline.isEmpty() && (openValue || extValue(els, eid) == null)) {
      sub = new ArrayList<>();
      for (Map<String, Object> x : inline) {
        if (!isTypeMarker(byId, id(x))) {
          sub.add(node(id(x)));
        }
      }
    }
    List<Map<String, Object>> cslices = new ArrayList<>();
    for (Map<String, Object> c : kidsOf(eid + ".coding")) {
      if (isSlice(id(c)) && !eq(c.get("max"), "0")) {
        cslices.add(c);
      }
    }
    Set<Object> bound = new HashSet<>();
    List<Map<String, Object>> required = new ArrayList<>();
    Set<String> coded = new HashSet<>();
    for (Map<String, Object> c : cslices) {
      bound.add(get(or(c.get("binding"), get(byIdOr(id(c) + ".code"), "binding"), new LinkedHashMap<>()), "valueSet"));
      if (min1(c)) {
        required.add(c);
      }
      Object fv = fixedValue(c);
      Object code = fv instanceof Map ? get(or(fv, new LinkedHashMap<>()), "code") : fixedValue(byId.get(id(c) + ".code"));
      if (code instanceof String) {
        coded.add(id(c));
      }
    }
    List<Map<String, Object>> openCodes = new ArrayList<>();
    for (Map<String, Object> c : required) {
      if (!coded.contains(id(c))) {
        openCodes.add(c);
      }
    }
    List<Map<String, Object>> optionalCodes = new ArrayList<>();
    for (Map<String, Object> c : cslices) {
      if (coded.contains(id(c)) && T(c.get("mustSupport")) && num(c, "min", 0) < 1) {
        optionalCodes.add(c);
      }
    }
    List<String> first1 = Py.head(types, 1);
    if (!T(sub) && (first1.equals(List.of("CodeableConcept")) || first1.equals(List.of("CodeableReference"))) && cslices.size() > 1
      && !expand.contains(eid) && (bound.size() > 1 || (required.size() > 1 && !openCodes.isEmpty()) || !optionalCodes.isEmpty())) {
      sub = new ArrayList<>();
      for (Map<String, Object> c : cslices) {
        if (visible(c) || (min1(c) && !hide.contains(id(c)))) {
          sub.add(node(id(c)));
        }
      }
      Map<String, Object> coding = byId.get(eid + ".coding");
      if (everything && !eq(get(or(coding.get("slicing"), EMPTY), "rules"), "closed")) {
        // in All elements, the codings no slice takes are one field after the slices
        sub.add(otherPart(T(get(or(coding.get("binding"), EMPTY), "valueSet")) ? coding : with(coding, "binding", e.get("binding"))));
      }
      // the concept's own supported parts, such as its text, stay beside the codings, and all of them in All elements
      for (Map<String, Object> c : children(eid)) {
        if (!id(c).equals(eid + ".coding") && visible(c) && (everything || supported(c)) && !extOnlyMs(c)) {
          Map<String, Object> cn = node(id(c));
          sub.add(cn);
          if (!T(cn.get("children"))) {
            sub.addAll(leafExtensions(id(c), false));
          }
        }
      }
    }
    Map<String, Object> n;
    if (T(sub)) {
      n = base(e, "group");
      n.put("children", sub);
      Map<String, Object> own = M(e.get("binding"));
      String whole = split(str(or(get(or(own, EMPTY), "valueSet"), "")), "|").get(0);
      // a value set a coding slice binds as firmly already says it
      boolean said = false;
      if (T(whole)) {
        for (Map<String, Object> c : cslices) {
          Object bd = or(c.get("binding"), get(byIdOr(id(c) + ".code"), "binding"), EMPTY);
          if (split(str(or(get(bd, "valueSet"), "")), "|").get(0).equals(whole)
            && STRICT.indexOf(str(get(bd, "strength", "example"))) <= STRICT.indexOf(str(get(own, "strength", "example")))) {
            said = true;
            break;
          }
        }
      }
      if (!cslices.isEmpty() && T(whole) && !said) {
        // the codings are split out, but the concept as a whole keeps its own binding
        Map<String, Object> t = new LinkedHashMap<>();
        addBinding(t, own, null, null);
        n.put("vs", t.get("vs"));
      }
      Map<String, Object> coding = !cslices.isEmpty() ? byId.get(eid + ".coding") : null;
      if (coding != null && min1(coding) && num(or(coding.get("base"), EMPTY), "min", 0) < 1) {
        // the codings split out are each optional, but one must be given
        ((List<Object>) n.computeIfAbsent("values", z -> new ArrayList<>())).add("Requires: " + label(coding));
      }
    } else if (!slices.isEmpty()) {
      n = base(e, "group");
      // the slices that must be given make the element itself required, whatever its own minimum says
      long need = 0;
      for (Map<String, Object> c : kidsOf(eid)) {
        if (isSlice(id(c)) && !eq(c.get("max"), "0")) {
          need += (long) num(c, "min", 0);
        }
      }
      String most = str(get(e, "max", "*"));
      if (need > num(e, "min", 0) && (most.equals("*") || need <= Long.parseLong(most))) {
        n.put("card", need + ".." + most);
      }
      if (!eid.endsWith("[x]")) {
        slicedInfo(n, e);
      }
      boolean datatype = !types.isEmpty() && (LEAF_TYPES.contains(types.get(0)) || isLower(head(types.get(0), 1))
        || List.of("HumanName", "Address").contains(types.get(0)));
      // the parts of the repetitions no slice takes are for All elements, and there are none under closed slicing
      boolean restParts = eid.endsWith("[x]") || everything && !eq(get(or(e.get("slicing"), new LinkedHashMap<>()), "rules"), "closed");
      // a sliced datatype keeps only the parts the profile supports, makes mandatory or (in All elements) constrains,
      // not one shown only for a supported extension listed on its own
      List<Map<String, Object>> ks = new ArrayList<>();
      for (Map<String, Object> c : children(eid)) {
        boolean kept = supported(c) || min1(c) || everything && inDiff(id(c), true);
        if (visible(c) && !(datatype && (isSlice(id(c)) || extOnlyMs(c) || !kept))) {
          Map<String, Object> cn = node(id(c));
          ks.add(cn);
          if (!datatype && !T(cn.get("children"))) {
            ks.addAll(leafExtensions(id(c), false));
          }
        }
      }
      Set<Object> partLabels = new HashSet<>();
      for (Map<String, Object> k : ks) {
        partLabels.add(k.get("label"));
      }
      if (!restParts) {
        List<Map<String, Object>> shownKs = new ArrayList<>();
        for (Map<String, Object> k : ks) {
          if (show.contains(k.get("path"))) {
            shownKs.add(k);
          }
        }
        ks = shownKs;
      }
      Map<String, Object> other = null;
      if (restParts && datatype && !eid.endsWith("[x]")) {
        // the repetitions no slice takes are one field of their own after the slices, not loose parts such as a lone assigner
        ks = new ArrayList<>();
        other = otherPart(e);
        n.remove("vs");
        n.remove("target");
      }
      for (Map<String, Object> s : slices) {
        Map<String, Object> sn = node(id(s));
        // a slice named like one of the element's parts takes the element's name too, e.g. Query entity beside Query
        if (partLabels.contains(sn.get("label")) && !labels.containsKey(id(s))) {
          String own = str(n.get("label"));
          sn.put("label", str(sn.get("label")) + " " + lower(head(own, 1)) + from(own, 1));
        }
        List<Map<String, Object>> one = maps(or(sn.get("children"), new ArrayList<>()));
        List<String> st = types(s);
        boolean fixedOne = false;
        if (one.size() == 1 && !T(one.get(0).get("children"))) {
          for (Object v : list(one.get(0), "values")) {
            if (str(v).startsWith("Fixed: ")) {
              fixedOne = true;
              break;
            }
          }
        }
        boolean plainSlice = st.isEmpty() || st.equals(List.of("BackboneElement")) || st.equals(List.of("Element"));
        if (fixedOne && plainSlice) {
          List<Map<String, Object>> held = sliceContent(s, str(one.get(0).get("path")));
          if (!held.isEmpty()) {
            // a slice shown by its fixed code alone also shows what it holds, such as its value or person
            List<Map<String, Object>> sk = new ArrayList<>();
            sn.put("children", sk);
            for (Map<String, Object> c : children(id(s))) {
              if (id(c).equals(one.get(0).get("path"))) {
                sk.add(one.get(0));
              } else if (held.contains(c)) {
                Map<String, Object> cn = node(id(c));
                sk.add(cn);
                if (!T(cn.get("children"))) {
                  sk.addAll(leafExtensions(id(c), false));
                }
              }
            }
          } else {
            // a slice of parts whose one part is its fixed code is one row
            Map<String, Object> merged = new LinkedHashMap<>();
            for (Map.Entry<String, Object> en : one.get(0).entrySet()) {
              if (!List.of("def", "ms", "collapsed").contains(en.getKey())) {
                merged.put(en.getKey(), en.getValue());
              }
            }
            for (String k : List.of("label", "card", "path", "desc", "def", "ms", "collapsed")) {
              if (sn.containsKey(k)) {
                merged.put(k, sn.get(k));
              }
            }
            ks.add(merged);
            continue;
          }
        }
        if (one.size() == 1 && !T(one.get(0).get("children")) && eq(one.get(0).get("path"), id(s) + ".resource") && plainSlice) {
          // a slice whose one part shown is the resource it holds, as a Bundle entry's, is one row: a link to that resource,
          // described by the slice's own text, not the base text of every entry
          Map<String, Object> core = coreElement(s);
          Set<Object> entry = new HashSet<>(Arrays.asList(textKey(core.get("short")), textKey(core.get("definition"))));
          Map<String, Object> ownT = new LinkedHashMap<>();
          for (String k : List.of("desc", "def")) {
            if (T(sn.get(k)) && !entry.contains(textKey(sn.get(k)))) {
              ownT.put(k, sn.get(k));
            }
          }
          Map<String, Object> held = one.get(0);
          Map<String, Object> merged = new LinkedHashMap<>();
          for (Map.Entry<String, Object> en : held.entrySet()) {
            if (!List.of("label", "card", "path", "desc", "def", "ms", "collapsed").contains(en.getKey())) {
              merged.put(en.getKey(), en.getValue());
            }
          }
          for (String k : List.of("label", "card", "path", "ms", "collapsed")) {
            if (sn.containsKey(k)) {
              merged.put(k, sn.get(k));
            }
          }
          Map<String, Object> texts = new LinkedHashMap<>();
          if (T(ownT.get("desc"))) {
            texts = ownT;
          } else {
            texts.put("desc", get(held, "desc", ""));
            texts.put("def", or(held.get("def"), ownT.get("def")));
          }
          for (Map.Entry<String, Object> en : texts.entrySet()) {
            if (T(en.getValue()) || en.getKey().equals("desc")) {
              merged.put(en.getKey(), en.getValue());
            }
          }
          if (T(held.get("ms"))) {
            merged.put("ms", true);
          }
          sn = merged;
        }
        ks.add(sn);
        if (!T(sn.get("children"))) {
          ks.addAll(leafExtensions(id(s), false));
        }
      }
      if (other != null) {
        ks.add(other);
      }
      if (datatype && restParts) {
        ks.addAll(leafExtensions(eid, true));
      }
      n.put("children", ks);
      if (!rest.isEmpty()) {
        // the choice's types that no slice takes
        ks.add(otherTypes(e, rest, taken, restMs));
      }
    } else if (!types.isEmpty() && (LEAF_TYPES.contains(types.get(0)) || isLower(head(types.get(0), 1)) || resourceTypes(types)
      || List.of("HumanName", "Address").contains(types.get(0)) && !partsSupported(eid, true)) && !expand.contains(eid)) {
      n = leaf(e);
      partNotes(n, e);
    } else {
      List<Map<String, Object>> ks = new ArrayList<>();
      List<Map<String, Object>> plainKids = new ArrayList<>();
      for (Map<String, Object> c : children(eid)) {
        if (visible(c)) {
          ks.add(c);
        }
      }
      for (Map<String, Object> c : children(eid)) {
        if (!prohibited(c) && !isTech(c) && !isSlice(id(c)) && !hide.contains(id(c)) && (everything || !technical(c))) {
          plainKids.add(c);
        }
      }
      if (ks.isEmpty()) {
        // an element shown without visible parts: show what it must contain, or the resource it holds (a Bundle entry),
        // or else everything it can; a Bundle entry shown for its technical full URL alone shows the resource it holds
        boolean tech = false;
        if (!everything) {
          for (Map<String, Object> c : children(eid)) {
            if (technical(c) && (T(c.get("mustSupport")) || msUnder.contains(id(c)) || min1(c))) {
              tech = true;
              break;
            }
          }
        }
        for (Map<String, Object> c : plainKids) {
          if (min1(c)) {
            ks.add(c);
          }
        }
        if (ks.isEmpty()) {
          for (Map<String, Object> c : plainKids) {
            if (resourceTypes(types(c))) {
              ks.add(c);
            }
          }
        }
        if (ks.isEmpty()) {
          for (Map<String, Object> c : plainKids) {
            if (!tech || eq(c.get("path"), "Bundle.entry.resource")) {
              ks.add(c);
            }
          }
        }
      }
      List<Map<String, Object>> built = new ArrayList<>();
      for (Map<String, Object> c : ks) {
        Map<String, Object> cn = node(id(c));
        List<Map<String, Object>> extra = !T(cn.get("children")) ? leafExtensions(id(c), false) : new ArrayList<>();
        if (flatten.contains(id(c)) && T(cn.get("children"))) {
          for (Map<String, Object> g : maps(cn.get("children"))) {
            g.put("card", combine(str(g.get("card")), str(cn.get("card"))));
          }
          built.addAll(maps(cn.get("children")));
        } else {
          built.add(cn);
        }
        built.addAll(extra);
      }
      if (built.isEmpty()) {
        return leaf(e);
      }
      n = base(e, "group");
      n.put("children", built);
    }
    Object fv = fixedValue(e);
    if (T(n.get("children")) && eq(n.get("type"), "group") && first1.equals(List.of("CodeableConcept")) && fv instanceof Map) {
      List<Map<String, Object>> cs = new ArrayList<>();
      for (Object c : list(fv, "coding")) {
        if (c instanceof Map && get(c, "code") instanceof String) {
          cs.add(M(c));
        }
      }
      if (!cs.isEmpty()) {
        List<String> shownL = new ArrayList<>();
        for (Map<String, Object> c : cs) {
          shownL.add(str(dispOr(c.get("display"), c.get("system"), c.get("code"), c.get("code"))));
        }
        String shown = String.join(", ", shownL);
        n.put("values", listOf("Fixed: " + shown));
        for (Map<String, Object> k : maps(n.get("children"))) {
          boolean fixed = false;
          for (Object v : list(k, "values")) {
            if (str(v).startsWith("Fixed: ")) {
              fixed = true;
            }
          }
          if (str(get(k, "path", "")).startsWith(eid + ":") && eq(k.get("type"), "coded") && !fixed) {
            k.put("values", listOf("Fixed: " + shown));
            k.put("options", listOf(shown));
            k.remove("more");
          }
        }
      }
    }
    for (Object extra : list(mapOr(cfg.get("attach")), eid)) {
      ((List<Object>) n.computeIfAbsent("children", z -> new ArrayList<>())).add(node(str(extra)));
    }
    finishLabels(n, e);
    String whole = null;
    if (T(n.get("children")) && T(example) && (first1.equals(List.of("Timing")) || first1.equals(List.of("Dosage")) || eid.endsWith(".repeat"))) {
      List<Object> vals = resolve(listOf(example), pathSegs(eid), root(eid));
      // each repetition's summary, e.g. each dosage of a dose that changes over time
      List<String> ws = new ArrayList<>();
      for (Object v : Py.head(vals, MAX_VALUES)) {
        String f = fmt(eid.endsWith(".repeat") ? dict("repeat", v) : v);
        if (T(f)) {
          ws.add(f);
        }
      }
      whole = String.join(SEP, dedupe(ws));
    }
    if (T(n.get("children"))) {
      List<Object> reps = T(example) && eid.contains(".") ? resolve(listOf(example), pathSegs(eid), root(eid)) : new ArrayList<>();
      Map<String, Object> full = example;
      Set<String> wasUsed = used;
      List<Object> fill = new ArrayList<>();
      List<Object> parts = new ArrayList<>();
      String sep = SEP;
      for (Object r : slices.isEmpty() && reps.size() > 1 ? Py.head(reps, MAX_VALUES) : List.of()) {
        Set<Id> drop = new HashSet<>();
        for (Object x : reps) {
          if (x != r) {
            drop.add(new Id(x));
          }
        }
        Object oneO = prune(full, drop);
        if (oneO == full || resolve(listOf(oneO), pathSegs(eid), root(eid)).size() >= reps.size()) {
          fill = new ArrayList<>();
          parts = new ArrayList<>();
          break;
        }
        Map<String, Object> one = M(oneO);
        // each repetition on its own, so values of different ones are not combined
        // parts are placed again, so forget they were (leaf extensions skip placed ids)
        example = one;
        used = new LinkedHashSet<>();
        for (String u : wasUsed) {
          if (!(u.startsWith(eid + ".") || u.startsWith(eid + ":"))) {
            used.add(u);
          }
        }
        b.copies.put(new Id(one), full);
        Map<String, Object> repNode;
        try {
          repNode = node(eid);
        } finally {
          b.copies.remove(new Id(one));
          example = full;
          used = wasUsed;
        }
        fill.add(repValues(repNode));
        if (T(repNode.get("ex"))) {
          parts.add(repNode.get("ex"));
        }
      }
      if (!fill.isEmpty()) {
        // the form fills the group once for each repetition
        n.put("fill", fill);
        walkLeaves(n, c -> c.remove("fx"));
      } else if (T(whole)) {
        parts = new ArrayList<>(List.of(whole));
      } else {
        parts = new ArrayList<>();
        sep = ", ";
        Set<String> seen = new HashSet<>();
        List<Map<String, Object>> ks = new ArrayList<>();
        for (Map<String, Object> c : maps(n.get("children"))) {
          if (!str(get(c, "path", "")).endsWith("extension:translation")) {
            ks.add(c);
          }
        }
        // a sliced element: one value per slice, and one of the repetitions no slice takes beside them; else the element's values as a whole
        List<Map<String, Object>> sliced = new ArrayList<>();
        List<Map<String, Object>> otherVals = new ArrayList<>();
        List<Map<String, Object>> notOther = new ArrayList<>();
        for (Map<String, Object> c : ks) {
          if (str(get(c, "path", "")).startsWith(eid + ":") && T(c.get("ex"))) {
            sliced.add(c);
          }
          if (eq(c.get("path"), eid) && eq(c.get("labelType"), "other")) {
            if (T(c.get("ex"))) {
              otherVals.add(c);
            }
          } else {
            notOther.add(c);
          }
        }
        if (sliced.isEmpty()) {
          ks = notOther;
        } else {
          ks = sliced;
          ks.addAll(otherVals);
        }
        int given = 0;
        List<String> named = new ArrayList<>();
        for (Map<String, Object> c : ks) {
          Object first = ((List<Object>) or(c.get("exs"), listOf(c.get("ex")))).get(0);
          List<String> fixedCode = new ArrayList<>();
          for (Object x : list(c, "values")) {
            if (str(x).startsWith("Fixed: ")) {
              fixedCode.add(str(x).substring("Fixed: ".length()));
            }
          }
          String cpath = str(get(c, "path", ""));
          if (!T(first) && eq(c.get("type"), "coded") && fixedCode.size() == 1 && (cpath.endsWith(".code") || cpath.endsWith(".type"))
            && fullmatch("[A-Z][a-z]+|\\S+\\s.*", fixedCode.get(0)) && !fullmatch("[\\d\\s]+", fixedCode.get(0))) {
            // a code the profile fixes names what the values beside it are (systolic, 117 mmHg)
            first = fixedCode.get(0);
            given++;
            named.add(fixedCode.get(0));
          }
          // the address of a record, such as a Bundle entry's full URL, says nothing about it
          Matcher address = re("https?://\\S+/([A-Z][A-Za-z]+)/[A-Za-z0-9.-]{1,64}").matcher(T(first) ? str(first) : "");
          boolean isAddress = address.matches();
          List<String> ts = types(byIdOr(cpath));
          if (T(first) && !ts.isEmpty() && List.of("uri", "url").containsAll(ts)
            && (str(first).startsWith("urn:uuid:") || str(first).startsWith("urn:oid:") || isAddress && b.isResource(address.group(1)))) {
            continue;
          }
          // nor does where a picture is, a generated identifier (urn:uuid), or a questionnaire item's link id and kind of answer;
          // a related artifact's document is what it points to, so its address stays (Device described in GUDID:, https://...)
          if (T(first) && ((ts.contains("Attachment") || eq(c.get("typeText"), "attachment")) && fullmatch("https?://\\S+", str(first))
            && !cpath.endsWith(".relatedArtifact.document")
            || fullmatch("urn:(?:uuid|oid):\\S+", str(first))
            || byId.containsKey(eid + ".linkId") && (cpath.equals(eid + ".linkId") || cpath.equals(eid + ".type")))) {
            continue;
          }
          String baseSeg = split(rpartition(str(get(c, "path", "")), ".")[2], ":").get(0);
          // a yes / no, also as the value of a choice that holds other types
          if (T(first) && (eq(c.get("type"), "bool") || baseSeg.endsWith("[x]") && List.of("true", "false").contains(first))) {
            first = str(List.of("extension", "modifierExtension").contains(baseSeg) ? c.get("label") : humanize(baseSeg)) + ": " + str(first);
          }
          if (T(first)) {
            List<String> bits = split(str(first), ", ");
            if (!seen.containsAll(bits)) {
              parts.add(first);
              seen.addAll(bits);
            }
          }
        }
        if (parts.size() <= given) {
          parts = new ArrayList<>(); // fixed codes alone say nothing of the example
        }
        // nor does a code's name that a value beside it starts with (Blood pressure cuff, adult size)
        List<Object> kept = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
          String p = str(parts.get(i));
          boolean drop = false;
          if (named.contains(p)) {
            Pattern starts = Pattern.compile(Pattern.quote(p) + "(?!\\w)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
            for (int j = 0; j < parts.size(); j++) {
              if (j != i && starts.matcher(str(parts.get(j))).lookingAt()) {
                drop = true;
                break;
              }
            }
          }
          if (!drop) {
            kept.add(parts.get(i));
          }
        }
        parts = kept;
        Set<Object> listed = new HashSet<>();
        for (Map<String, Object> s : slices) {
          for (Map<String, Object> t : maps(s, "type")) {
            listed.add(t.get("code"));
          }
        }
        boolean slicedKids = false;
        for (Map<String, Object> c : maps(n.get("children"))) {
          slicedKids |= isSlice(str(get(c, "path", "")));
        }
        if (parts.isEmpty() && (!slices.isEmpty() || slicedKids) && !(eid.endsWith("[x]") && !listed.contains(exampleType(eid)))) {
          parts = new ArrayList<>(exampleValues(eid));
          sep = SEP;
        }
      }
      List<String> texts = new ArrayList<>();
      for (Object r : reps) {
        if (r instanceof Map && get(r, "text") instanceof String) {
          texts.add(str(langText(r, "text")));
        }
      }
      if (first1.equals(List.of("CodeableConcept")) && parts.size() == 1 && texts.size() == 1 && !casefold(str(parts.get(0))).contains(casefold(texts.get(0)))
        && maps(n.get("children")).stream().noneMatch(c -> eq(c.get("path"), eid + ".text"))) {
        // a concept's own wording, when no part of the group shows it
        parts = new ArrayList<>(List.of(str(parts.get(0)) + " (" + texts.get(0) + ")"));
      }
      if (!parts.isEmpty()) {
        List<String> ps = new ArrayList<>();
        for (Object x : parts) {
          ps.add(str(x));
        }
        n.put("ex", listing(ps, sep));
      } else {
        n.remove("ex");
      }
    }
    if (collapsed.contains(eid)) {
      n.put("collapsed", true);
    }
    return n;
  }

  /**
   * Gives an element that has the same structure as another (a contentReference) a copy of that element's parts from the base definition, so it
   * is drawn as the group it is; False for one that repeats an element it sits in.
   */
  boolean contentParts(Map<String, Object> e) {
    String[] cr = partition(str(e.get("contentReference")), "#");
    String url = cr[0];
    String target = cr[2];
    String path = str(e.get("path"));
    if (T(e.get("copied")) || path.equals(target)) {
      return false;
    }
    Map<String, Object> base = or(b.sdByUrl(T(url) ? url : "http://hl7.org/fhir/StructureDefinition/" + split(target, ".").get(0)), sd);
    List<Map<String, Object>> parts = new ArrayList<>();
    for (Map<String, Object> x : maps(get(base, "snapshot", new LinkedHashMap<>()), "element")) {
      if (str(get(x, "id", "")).startsWith(target + ".") && !isSlice(id(x)) && str(x.get("path")).startsWith(target + ".")) {
        parts.add(x);
      }
    }
    if (parts.isEmpty()) {
      return false;
    }
    List<Map<String, Object>> copies = new ArrayList<>();
    for (Map<String, Object> x : parts) {
      Map<String, Object> c = new LinkedHashMap<>();
      for (Map.Entry<String, Object> en : x.entrySet()) {
        if (!en.getKey().equals("mustSupport")) {
          c.put(en.getKey(), en.getValue());
        }
      }
      c.put("id", id(e) + id(x).substring(target.length()));
      c.put("path", path + str(x.get("path")).substring(target.length()));
      c.put("copied", true);
      copies.add(c);
    }
    List<Map<String, Object>> all = new ArrayList<>(els);
    all.addAll(copies);
    els = all;
    for (Map<String, Object> c : copies) {
      byId.put(id(c), c);
      kids.computeIfAbsent(parentId(id(c)), k -> new ArrayList<>()).add(c);
    }
    if (path.startsWith(target + ".") && !everything) {
      String outer = id(e).startsWith(target + ".") ? head(id(e), target.length()) : null;
      for (Map<String, Object> c : copies) {
        Map<String, Object> own = outer != null ? byId.get(outer + id(c).substring(id(e).length())) : null;
        if (own != null && !T(own.get("copied")) && visible(own)) {
          show.add(id(c));
        }
      }
    }
    return true;
  }

  void datatypeParts(Map<String, Object> e) {
    datatypeParts(e, 0);
  }

  /**
   * Gives an element whose snapshot leaves out its datatype's parts a copy of them: those of the datatype profile its type names, whose
   * constraints and Must Support apply to it, or for a structured datatype such as Dosage, drawn as a group, those of the datatype. The same
   * for its parts that name a datatype profile, such as a link's identifier.
   */
  void datatypeParts(Map<String, Object> e, int depth) {
    String eid = id(e);
    List<String> types = types(e);
    if (types.size() != 1 || types.get(0).equals("Extension") || T(e.get("contentReference")) || resourceTypes(types)) {
      return;
    }
    if (kids.containsKey(eid)) {
      for (Map<String, Object> c : depth < 2 ? new ArrayList<>(kids.get(eid)) : List.<Map<String, Object>>of()) {
        datatypeParts(c, depth + 1);
      }
      return;
    }
    if (types.get(0).equals("Reference")) {
      return;
    }
    List<String> profs = new ArrayList<>();
    for (Map<String, Object> t : maps(e, "type")) {
      for (Object p : list(t, "profile")) {
        if (!str(p).startsWith("http://hl7.org/fhir/StructureDefinition/")) {
          profs.add(split(str(p), "|").get(0));
        }
      }
    }
    profs = dedupe(profs);
    Map<String, Object> own = profs.size() == 1 ? b.sdByUrl(profs.get(0)) : null;
    Map<String, Object> dsd = T(own) ? own
      : STRUCTURED.contains(types.get(0)) && profs.isEmpty() ? b.sdByUrl("http://hl7.org/fhir/StructureDefinition/" + types.get(0)) : null;
    List<Map<String, Object>> des = dsd == null ? List.of() : maps(get(dsd, "snapshot", new LinkedHashMap<>()), "element");
    if (des.isEmpty() || !T(own) && depth > 0) {
      return;
    }
    String root = id(des.get(0));
    String rootPath = str(des.get(0).get("path"));
    Object fv = fixedValue(e);
    List<Map<String, Object>> copies = new ArrayList<>();
    for (Map<String, Object> x : des.subList(1, des.size())) {
      if (!(id(x).startsWith(root + ".") || id(x).startsWith(root + ":"))) {
        continue;
      }
      Map<String, Object> c = new LinkedHashMap<>();
      for (Map.Entry<String, Object> en : x.entrySet()) {
        String k = en.getKey();
        if (!T(own) && k.equals("mustSupport")) {
          continue;
        }
        // a value the element's own pattern gives a part stands over the datatype profile's
        if ((k.startsWith("fixed") || k.startsWith("pattern")) && T(dig(fv, split(str(x.get("path")).substring(rootPath.length() + 1).replace("[x]", ""), ".")))) {
          continue;
        }
        c.put(k, en.getValue());
      }
      c.put("id", eid + id(x).substring(root.length()));
      c.put("path", str(e.get("path")) + str(x.get("path")).substring(root.length()));
      c.put("copied", true);
      copies.add(c);
    }
    List<Map<String, Object>> all = new ArrayList<>(els);
    all.addAll(copies);
    els = all;
    for (Map<String, Object> c : copies) {
      byId.put(id(c), c);
      kids.computeIfAbsent(parentId(id(c)), k -> new ArrayList<>()).add(c);
    }
    if (T(own)) {
      // the profile's supported parts and their containers, below the element itself
      for (Map<String, Object> c : copies) {
        String cur = parentId(id(c));
        while (T(c.get("mustSupport")) && (cur.startsWith(eid + ".") || cur.startsWith(eid + ":"))) {
          msUnder.add(cur);
          cur = parentId(cur);
        }
      }
    }
  }

  private boolean anyVisible(List<Map<String, Object>> cs) {
    for (Map<String, Object> c : cs) {
      if (visible(c)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Marks the type words a type slice's label ends in, and tidies the labels of its parts. finish_labels(n, e) in generate.py.
   */
  void finishLabels(Map<String, Object> n, Map<String, Object> e) {
    String words = typeSliceWords(rpartition(id(e), ".")[2], e);
    if (T(words) && str(n.get("label")).endsWith(" (" + words + ")")) {
      n.put("labelType", words);
    }
    Object kids = n.get("children");
    if (kids instanceof List && T(kids)) {
      siblingLabels((List<Map<String, Object>>) kids);
    }
  }

  /**
   * Labels a reader can tell apart: a group whose one part has its name gives way to that part (Location > Location), and siblings of one name
   * are told apart by their own titles or names (an extension usage beside the element usage).
   */
  void siblingLabels(List<Map<String, Object>> kids) {
    for (int i = 0; i < kids.size(); i++) {
      Map<String, Object> c = kids.get(i);
      List<Map<String, Object>> one = eq(c.get("type"), "group") && T(c.get("children")) ? maps(c.get("children")) : null;
      if (one != null && one.size() == 1 && labelKey(str(one.get(0).get("label"))).equals(labelKey(str(c.get("label"))))
        && !isSlice(str(get(one.get(0), "path", ""))) && !labels.containsKey(c.get("path"))) {
        Map<String, Object> o = one.get(0);
        o.put("card", combine(str(o.get("card")), str(c.get("card"))));
        for (Map.Entry<String, Object> en : c.entrySet()) {
          String k = en.getKey();
          if (!List.of("children", "path", "card", "label", "type", "collapsed").contains(k) && !o.containsKey(k)) {
            o.put(k, en.getValue());
          }
        }
        kids.set(i, o);
      }
    }
    Map<String, List<Map<String, Object>>> same = new LinkedHashMap<>();
    for (Map<String, Object> c : kids) {
      same.computeIfAbsent(labelKey(str(c.get("label"))), k -> new ArrayList<>()).add(c);
    }
    for (List<Map<String, Object>> g : same.values()) {
      if (g.size() <= 1) {
        continue;
      }
      // the base element keeps the name, the extensions and slices beside it take their own
      List<Map<String, Object>> group = new ArrayList<>(g);
      group.sort((p, q) -> Boolean.compare(isSlice(str(get(p, "path", ""))), isSlice(str(get(q, "path", "")))));
      Set<String> taken = new HashSet<>();
      for (Map<String, Object> c : kids) {
        taken.add(labelKey(str(c.get("label"))));
      }
      for (Map<String, Object> c : group.subList(1, group.size())) {
        Map<String, Object> x = byId.get(c.get("path"));
        if (x == null || labels.containsKey(c.get("path")) || labelLike(x.get("label"))) {
          continue;
        }
        Object title = extTitle(x);
        String lastSeg = rpartition(id(x), ".")[2];
        String after = partition(lastSeg, ":")[2];
        // the profile's own short first; a text the others of the name share, as the same extension on two fields, tells nothing apart
        Set<String> copied = new HashSet<>();
        List<Object> ts = new ArrayList<>();
        ts.add(title);
        ts.addAll(extTexts(x));
        for (Object t : ts) {
          if (T(t)) {
            copied.add(textKey(t));
          }
        }
        Object own = !copied.contains(textKey(x.get("short"))) ? x.get("short") : null;
        Set<String> shared = new HashSet<>();
        for (Map<String, Object> o : group) {
          if (o != c) {
            Map<String, Object> y = byId.containsKey(o.get("path")) ? byId.get(o.get("path")) : new LinkedHashMap<>();
            for (Object t : Arrays.asList(y.get("short"), extTitle(y))) {
              if (T(t)) {
                shared.add(textKey(t));
              }
            }
          }
        }
        for (Object cand : Arrays.asList(own, title, x.get("short"), humanize(T(after) ? after : lastSeg))) {
          if (nameLike(cand, x) && !taken.contains(labelKey(nameText(cand))) && !shared.contains(textKey(cand))) {
            c.put("label", words(nameText(cand), x));
            taken.add(labelKey(str(c.get("label"))));
            break;
          }
        }
      }
      // those no text of their own tells apart are told apart by where they hang
      List<Map<String, Object>> still = new ArrayList<>();
      for (Map<String, Object> c : group) {
        if (labelKey(str(c.get("label"))).equals(labelKey(str(group.get(0).get("label"))))) {
          still.add(c);
        }
      }
      for (Map<String, Object> c : still.size() > 1 ? still : List.<Map<String, Object>>of()) {
        String tail = hungOn(c, still);
        if (T(tail) && !labels.containsKey(c.get("path")) && !taken.contains(labelKey(str(c.get("label")) + " (" + tail + ")"))) {
          c.put("label", str(c.get("label")) + " (" + tail + ")");
          taken.add(labelKey(str(c.get("label"))));
        }
      }
    }
  }

  /**
   * What tells a node apart from others of its name by where it hangs: the slice or element it is drawn from (view type in
   * orderDetail:viewType.extension:orderDetailType), or being an extension beside an element of the name; null when nothing does.
   */
  String hungOn(Map<String, Object> c, List<Map<String, Object>> group) {
    List<String> own = split(str(or(c.get("path"), "")), ".");
    List<List<String>> others = new ArrayList<>();
    for (Map<String, Object> o : group) {
      if (o != c && T(o.get("path"))) {
        others.add(split(str(o.get("path")), "."));
      }
    }
    if (others.isEmpty() || own.size() < 2) {
      return null;
    }
    int k = own.size();
    for (int i = 0; i < own.size(); i++) {
      final int fi = i;
      if (others.stream().anyMatch(p -> p.size() <= fi || !p.get(fi).equals(own.get(fi)))) {
        k = i;
        break;
      }
    }
    if (k >= own.size()) {
      return null;
    }
    String seg = own.get(k);
    if (k == own.size() - 1) {
      java.util.function.Predicate<List<String>> ext = segs -> List.of("extension", "modifierExtension").contains(split(segs.get(segs.size() - 1), ":").get(0));
      return ext.test(own) && !others.stream().allMatch(ext) ? "extension" : null;
    }
    // a remainder of the slices beside it is the element itself
    final int fk = k;
    if (!seg.contains(":") && others.stream().anyMatch(p -> p.size() > fk && split(p.get(fk), ":").get(0).equals(seg))) {
      return null;
    }
    Map<String, Object> e = byId.get(String.join(".", own.subList(0, k + 1)));
    String label = T(e) ? str(label(e)) : humanize(T(partition(seg, ":")[2]) ? partition(seg, ":")[2] : seg);
    // a choice's type slice named by its type is told by the type alone: Value uncertainty (range), not (value (range))
    String words = T(e) ? typeSliceWords(seg, e) : null;
    if (T(words) && labelKey(label).equals(labelKey(typeSliceLabel(seg, e)))) {
      return words;
    }
    return isLower(Py.from(Py.head(label, 2), 1)) ? lower(head(label, 1)) + from(label, 1) : label;
  }

  private Object extTitle(Map<String, Object> x) {
    return T(x) && types(x).equals(List.of("Extension")) ? get(or(extSd(x), new LinkedHashMap<>()), "title") : null;
  }

  /** A type slice of a choice that only restates one of its types, as snapshot generators add one per type. */
  boolean plainTypeSlice(Map<String, Object> c, Map<String, Object> e) {
    boolean implied = false;
    for (Object x : list(c, "extension")) {
      if (x instanceof Map && str(get(x, "url", "")).endsWith("implied-type-slice")) {
        implied = true;
      }
    }
    if (!implied && (T(c.get("mustSupport")) || min1(c) || diff.contains(id(c)))) {
      return false;
    }
    if (list(c, "type").size() != 1 || show.contains(id(c)) || labels.containsKey(id(c)) || descs.containsKey(id(c))) {
      return false;
    }
    Map<String, Object> t0 = M(list(c, "type").get(0));
    Map<String, Object> own = new LinkedHashMap<>();
    for (Map<String, Object> t : maps(e, "type")) {
      if (eq(t.get("code"), t0.get("code"))) {
        own = t;
        break;
      }
    }
    for (String k : List.of("profile", "targetProfile")) {
      if (!Objects.equals(t0.get(k), own.get(k))) {
        return false;
      }
    }
    Map<String, Object> mine = or(M(c.get("binding")), new LinkedHashMap<>());
    Map<String, Object> whole = or(M(e.get("binding")), new LinkedHashMap<>());
    if (T(mine.get("valueSet")) && !(Objects.equals(mine.get("valueSet"), whole.get("valueSet")) && Objects.equals(mine.get("strength"), whole.get("strength")))) {
      return false;
    }
    List<Map<String, Object>> under = new ArrayList<>();
    for (Map<String, Object> x : els) {
      if (id(x).startsWith(id(c) + ".")) {
        under.add(x);
      }
    }
    List<Map<String, Object>> all = new ArrayList<>(under);
    all.add(0, c);
    for (Map<String, Object> x : all) {
      for (String k : x.keySet()) {
        if (k.startsWith("fixed") || k.startsWith("pattern") || k.startsWith("minValue") || k.startsWith("maxValue")) {
          return false;
        }
      }
    }
    for (Map<String, Object> x : under) {
      if (T(x.get("mustSupport")) || diff.contains(id(x)) || show.contains(id(x)) || isSlice(id(x)) && !eq(x.get("max"), "0")) {
        return false;
      }
    }
    return true;
  }

  /** One field for the types of a choice that no type slice takes, e.g. Deceased (yes / no) beside a dateTime slice. */
  /** True when a binding binds one of these types: a units value set a quantity, any other a coded or text type. */
  boolean fits(Object binding, List<String> types) {
    boolean units = b.unitsOnly(binding);
    for (String t : types) {
      if (units ? eq(TYPE_MAP.get(t), "quantity") && !t.equals("Money") : bindable(List.of(t)) && !eq(TYPE_MAP.get(t), "quantity")) {
        return true;
      }
    }
    return false;
  }

  /**
   * The binding of a choice's type slice: the profile's own, on the slice or else on the choice, wins over one it inherits, and a type slice
   * without one carries the choice's.
   */
  Object typeBinding(Map<String, Object> choice, Map<String, Object> ts) {
    Map<String, Object> whole = M(or(choice.get("binding"), new LinkedHashMap<>()));
    Map<String, Object> mine = M(or(ts.get("binding"), new LinkedHashMap<>()));
    List<String> codes = new ArrayList<>();
    for (Map<String, Object> t : maps(ts, "type")) {
      codes.add(str(t.get("code")));
    }
    if (T(whole.get("valueSet")) && !fits(whole, codes)) {
      whole = new LinkedHashMap<>();
    }
    if (!T(whole.get("valueSet")) || diffBound.contains(ts.get("id")) || T(mine.get("valueSet")) && !diffBound.contains(choice.get("id"))) {
      return T(mine.get("valueSet")) ? mine : T(whole) ? whole : null;
    }
    return whole;
  }

  /**
   * One field for the types of a choice that no type slice takes, e.g. Deceased (yes / no) beside a dateTime slice, supported only when the
   * choice is supported for them.
   */
  Map<String, Object> otherTypes(Map<String, Object> e, List<String> rest, Set<Object> taken, boolean ms) {
    Map<String, Object> held = example;
    if (!rest.contains(exampleType(id(e)))) {
      example = null;
    }
    List<Object> ts = new ArrayList<>();
    for (Map<String, Object> t : maps(e, "type")) {
      if (rest.contains(t.get("code"))) {
        ts.add(t);
      }
    }
    Map<String, Object> n = leaf(with(e, "type", ts, "binding", fits(e.get("binding"), rest) ? e.get("binding") : null));
    example = held;
    if (!ms) {
      n.remove("ms");
    }
    // a type that reads as one a type slice takes, such as an instant beside a dateTime slice, is entered there
    Set<String> said = new HashSet<>();
    for (Object t : taken) {
      said.add(typeWord(str(t)));
    }
    List<String> all = new ArrayList<>();
    for (String t : rest) {
      all.add(typeWord(t));
    }
    all = dedupe(all);
    List<String> words = new ArrayList<>();
    for (String w : all) {
      if (!said.contains(w)) {
        words.add(w);
      }
    }
    if (words.isEmpty()) {
      words = all;
    }
    if (T(n.get("typeText")) && !eq(n.get("typeText"), "any type")) {
      List<String> tk = new ArrayList<>();
      for (Object t : taken) {
        tk.add(str(t));
      }
      Set<String> saidT = taken.isEmpty() ? new HashSet<>() : new HashSet<>(split(typeText(tk), " or "));
      List<String> ws = new ArrayList<>();
      for (String w : split(str(n.get("typeText")), " or ")) {
        if (!saidT.contains(w)) {
          ws.add(w);
        }
      }
      n.put("typeText", String.join(" or ", ws.isEmpty() ? split(str(n.get("typeText")), " or ") : ws));
    }
    n.put("labelType", words.size() == 1 ? words.get(0) : words.size() <= 3 ? String.join(" or ", words) : "other types");
    n.put("label", str(n.get("label")) + " (" + str(n.get("labelType")) + ")");
    n.put("card", "0.." + str(get(e, "max", "*")));
    return n;
  }

  /** One field for the repetitions of an open-sliced datatype that no slice takes, e.g. Identifier (other), with the example's ones. */
  Map<String, Object> otherPart(Map<String, Object> e) {
    Map<String, Object> held = example;
    String eid = id(e);
    if (T(held)) {
      // the example's repetitions a slice takes are that slice's: what is left in each object holding them is this field's
      List<Object> owners = new ArrayList<>();
      String key = partition(rpartition(eid, ".")[2], ":")[0];
      resolve(listOf(held), pathSegs(eid), root(eid), false, owners);
      Set<Id> taken = new HashSet<>();
      for (Map<String, Object> s : kidsOf(eid)) {
        if (isSlice(id(s))) {
          for (Object v : resolve(listOf(held), pathSegs(id(s)), root(id(s)))) {
            taken.add(new Id(v));
          }
        }
      }
      Map<Id, Object> cut = new HashMap<>();
      for (Object o : owners) {
        if (!(o instanceof Map)) {
          continue;
        }
        Map<String, Object> om = M(o);
        boolean any = false;
        for (Object x : asList(om.get(key))) {
          any |= taken.contains(new Id(x));
        }
        if (!any) {
          continue;
        }
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> en : om.entrySet()) {
          if (en.getKey().equals(key)) {
            List<Object> left = new ArrayList<>();
            for (Object x : asList(en.getValue())) {
              if (!taken.contains(new Id(x))) {
                left.add(x);
              }
            }
            copy.put(en.getKey(), left);
          } else {
            copy.put(en.getKey(), en.getValue());
          }
        }
        cut.put(new Id(o), copy);
      }
      example = cut.isEmpty() ? held : M(replace(held, cut));
      if (example != held) {
        b.copies.put(new Id(example), held);
      }
    }
    Map<String, Object> n;
    try {
      n = leaf(e);
    } finally {
      if (example != held) {
        b.copies.remove(new Id(example));
      }
      example = held;
    }
    partNotes(n, e);
    n.put("labelType", "other");
    n.put("label", str(n.get("label")) + " (other)");
    n.put("card", "0.." + str(get(e, "max", "*")));
    return n;
  }

  /**
   * The parts of an element drawn as one field that the profile makes mandatory or supports, e.g. 'Requires: Start, End' on a period. A field
   * holding supported parts is itself supported. Of a resource held inline, as a Bundle entry's, only the parts this profile itself constrains
   * count: the rest are the held resource's own profile's.
   */
  void partNotes(Map<String, Object> n, Map<String, Object> e) {
    String eid = id(e);
    List<String> ts = types(e);
    if (ts.equals(List.of("Narrative"))) {
      return;
    }
    if (ts.equals(List.of("Extension"))) {
      // an extension's value is the field: the parts of that value
      List<String> cands = new ArrayList<>();
      cands.add(eid + ".value[x]");
      for (Map<String, Object> k : kidsOf(eid + ".value[x]")) {
        if (isSlice(id(k)) && !eq(k.get("max"), "0")) {
          cands.add(id(k));
        }
      }
      String found = null;
      for (String x : cands) {
        if (!kidsOf(x).isEmpty() && byId.containsKey(x)) {
          found = x;
          break;
        }
      }
      if (found == null) {
        return;
      }
      eid = found;
      ts = types(byId.get(eid));
    }
    boolean heldRes = resourceTypes(ts);
    List<Map<String, Object>> parts = new ArrayList<>();
    for (Map<String, Object> c : kidsOf(eid)) {
      if (!isSlice(id(c)) && !isTech(c) && !prohibited(c) && !hide.contains(id(c)) && (!heldRes || diff.contains(id(c)))) {
        parts.add(c);
      }
    }
    // (not from a datatype profile, which supports parts of the field only where the field is)
    for (Map<String, Object> c : parts) {
      if (T(c.get("mustSupport")) && !T(c.get("copied"))) {
        n.put("ms", true);
        break;
      }
    }
    List<Object> values = list(n, "values");
    for (Object v : values) {
      if (str(v).startsWith("Fixed: ")) {
        // nothing is left to enter in a field whose value is fixed
        return;
      }
    }
    String code = ts.size() == 1 ? ts.get(0) : null;
    // the part that is the field's value itself, as a link's reference, and the parts a value shown on the field fills, as its type or unit
    // (a part's value set lists what it may hold, not that it is given)
    Set<Object> bound = new HashSet<>();
    Object vs = or(n.get("vs"), new LinkedHashMap<>());
    bound.add(get(vs, "on"));
    for (Object a : list(vs, "also")) {
      bound.add(get(a, "on"));
    }
    Set<String> filled = new HashSet<>(code != null && CARRIER_PARTS.containsKey(code) ? CARRIER_PARTS.get(code) : List.of());
    for (Map<String, Object> c : parts) {
      String h = humanize(lastPath(c));
      if (!bound.contains(h) && values.stream().anyMatch(v -> str(v).startsWith(h + ": "))) {
        filled.add(lastPath(c));
      }
    }
    if (QUANTITY_TYPES.contains(code) && values.stream().anyMatch(v -> str(v).startsWith("Unit: ") || str(v).startsWith("Currency: "))) {
      filled.addAll(List.of("unit", "code", "system"));
    }
    List<Map<String, Object>> open = new ArrayList<>();
    for (Map<String, Object> c : parts) {
      if (fixedValue(c) == null && fixedPart(eid, lastPath(c)) == null && !filled.contains(lastPath(c))) {
        open.add(c);
      }
    }
    Map<String, Object> coding = byId.get(eid + ".coding");
    if (eq(code, "CodeableConcept") && coding != null && !prohibited(coding)) {
      // the parts of a concept's codings, such as their display, past what picking a code fills in
      for (Map<String, Object> c : kidsOf(id(coding))) {
        if (!isSlice(id(c)) && !isTech(c) && !prohibited(c) && !hide.contains(id(c)) && fixedValue(c) == null
          && !CARRIER_PARTS.get("Coding").contains(lastPath(c))) {
          open.add(c);
        }
      }
    }
    List<Map<String, Object>> need = new ArrayList<>();
    List<Map<String, Object>> ms = new ArrayList<>();
    for (Map<String, Object> c : open) {
      if (min1(c) && num(or(c.get("base"), new LinkedHashMap<>()), "min", 0) < 1) {
        need.add(c);
      }
    }
    for (Map<String, Object> c : open) {
      if (T(c.get("mustSupport")) && !need.contains(c)) {
        ms.add(c);
      }
    }
    for (Object[] wc : new Object[][] {{"Requires", need}, {"Must support", ms}}) {
      List<Map<String, Object>> cs = (List<Map<String, Object>>) wc[1];
      // a quantity's unit is one part to a reader, its code and system included
      List<String> names = new ArrayList<>();
      for (Map<String, Object> c : cs) {
        names.add(QUANTITY_TYPES.contains(code) && List.of("unit", "code", "system").contains(lastPath(c)) ? "Unit" : str(label(c)));
      }
      names = dedupe(names);
      if (!names.isEmpty()) {
        ((List<Object>) n.computeIfAbsent("values", z -> new ArrayList<>())).add(wc[0] + ": " + String.join(", ", names));
      }
    }
  }

  private static String lastPath(Map<String, Object> c) {
    return rpartition(str(c.get("path")), ".")[2];
  }

  /** True when an element holds a resource inline (Bundle entry, contained, parameter) rather than a datatype. */
  boolean resourceTypes(List<String> types) {
    if (types.isEmpty()) {
      return false;
    }
    for (String t : types) {
      if (TYPE_MAP.containsKey(t) || !eq(get(or(b.sdByUrl("http://hl7.org/fhir/StructureDefinition/" + t), new LinkedHashMap<>()), "kind"), "resource")) {
        return false;
      }
    }
    return true;
  }

  /** The texts of the resources and profiles an element holding a resource inline may hold: they say what that resource is, not what the element is for. */
  Set<String> heldTexts(Map<String, Object> e) {
    List<String> types = types(e);
    Set<String> out = new HashSet<>();
    if (!resourceTypes(types)) {
      return out;
    }
    for (Map<String, Object> t : maps(e, "type")) {
      if (!types.contains(t.get("code"))) {
        continue;
      }
      List<Object> urls = new ArrayList<>();
      urls.add("http://hl7.org/fhir/StructureDefinition/" + str(t.get("code")));
      urls.addAll(list(t, "profile"));
      for (Object url : urls) {
        Map<String, Object> sd = or(b.sdByUrl(str(url)), new LinkedHashMap<>());
        List<Map<String, Object>> es = maps(get(sd, "snapshot", new LinkedHashMap<>()), "element");
        Map<String, Object> root = es.isEmpty() ? new LinkedHashMap<>() : es.get(0);
        for (Object x : Arrays.asList(sd.get("title"), sd.get("name"), sd.get("description"), root.get("short"), root.get("definition"), b.titleFor(str(url)))) {
          if (x instanceof String) {
            out.add(textKey(x));
          }
        }
      }
    }
    out.remove("");
    return out;
  }

  boolean partsSupported(String eid, boolean own) {
    if (!own) {
      return partsSupported(eid);
    }
    List<String> under = new ArrayList<>();
    if (msUnder.contains(eid)) {
      for (Map<String, Object> d : els) {
        if ((id(d).startsWith(eid + ".") || id(d).startsWith(eid + ":")) && (T(d.get("mustSupport")) || show.contains(id(d)))) {
          under.add(id(d));
        }
      }
    }
    if (noMs) {
      for (Object d : constrained) {
        if (str(d).startsWith(eid + ".") || str(d).startsWith(eid + ":")) {
          under.add(str(d));
        }
      }
    }
    for (String d : under) {
      boolean ext = false;
      for (String seg : split(d.substring(eid.length() + 1), ".")) {
        if (List.of("extension", "modifierExtension").contains(split(seg, ":").get(0))) {
          ext = true;
        }
      }
      if (!ext) {
        return true;
      }
    }
    return false;
  }

  /**
   * The parts of slice s beside its fixed code (element shown): those the profile constrains, on this slice, on the sliced element or on its
   * other slices, or else the mandatory ones, or else all it can hold.
   */
  List<Map<String, Object>> sliceContent(Map<String, Object> s, String shown) {
    List<Map<String, Object>> plain = new ArrayList<>();
    for (Map<String, Object> c : children(id(s))) {
      if (!id(c).equals(shown) && !isSlice(id(c)) && !prohibited(c) && !isTech(c) && !hide.contains(id(c)) && (everything || !technical(c))) {
        plain.add(c);
      }
    }
    String whole = parentId(id(s));
    List<String> owners = new ArrayList<>();
    owners.add(whole);
    for (Map<String, Object> k : kidsOf(whole)) {
      if (isSlice(id(k))) {
        owners.add(id(k));
      }
    }
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> c : plain) {
      String rel = id(c).substring(id(s).length());
      boolean hit = false;
      for (String o : owners) {
        for (Object d : constrained) {
          String ds = str(d);
          if (ds.equals(o + rel) || ds.startsWith(o + rel + ".") || ds.startsWith(o + rel + ":")) {
            hit = true;
          }
        }
      }
      if (hit) {
        out.add(c);
      }
    }
    if (out.isEmpty()) {
      for (Map<String, Object> c : plain) {
        if (min1(c)) {
          out.add(c);
        }
      }
    }
    return out.isEmpty() ? plain : out;
  }

  /** True when the profile supports parts of an element, or constrains them in a profile without Must Support. */
  boolean partsSupported(String eid) {
    if (msUnder.contains(eid)) {
      return true;
    }
    if (noMs) {
      for (Object d : constrained) {
        if (str(d).startsWith(eid + ".") || str(d).startsWith(eid + ":")) {
          return true;
        }
      }
    }
    return false;
  }

  /** A part the profile marks itself: Must Support (or holding such parts), configured to show, or constrained by a profile without Must Support. */
  boolean supported(Map<String, Object> c) {
    return T(c.get("mustSupport")) || show.contains(id(c)) || partsSupported(id(c)) || noMs && constrained.contains(id(c));
  }

  /** What a sliced element drawn as a group says of the values no slice takes: its binding and reference targets. */
  void slicedInfo(Map<String, Object> n, Map<String, Object> e) {
    List<String> types = types(e);
    if (T(get(or(e.get("binding"), new LinkedHashMap<>()), "valueSet")) && bindable(types)) {
      Map<String, Object> t = new LinkedHashMap<>();
      addBinding(t, M(e.get("binding")), null, null);
      n.put("vs", t.get("vs"));
    }
    List<String> names = new ArrayList<>();
    for (Map<String, Object> t : maps(e, "type")) {
      if (types.contains(t.get("code"))) {
        for (Object p : list(t, "targetProfile")) {
          names.add(b.titleFor(str(p)));
        }
      }
    }
    // under closed slicing no value is left to the element itself, so its slices give the targets
    boolean closed = eq(get(or(e.get("slicing"), new LinkedHashMap<>()), "rules"), "closed");
    if (!names.isEmpty() && !closed) {
      n.put("target", b.targetText(dedupe(names)));
    }
    if (!types.isEmpty() && types.stream().allMatch(t -> t.equals("Reference"))) {
      n.put("type", "link");
      if (!closed) {
        n.putIfAbsent("target", "Any resource");
      }
    }
  }

  boolean extOnlyMs(Map<String, Object> c) {
    String cid = id(c);
    if (T(c.get("mustSupport")) || show.contains(cid) || min1(c) || !msUnder.contains(cid)) {
      return false;
    }
    List<String> under = new ArrayList<>();
    for (Map<String, Object> d : els) {
      String did = id(d);
      if ((did.startsWith(cid + ".") || did.startsWith(cid + ":")) && (T(d.get("mustSupport")) || show.contains(did))) {
        under.add(did.substring(cid.length() + 1));
      }
    }
    if (under.isEmpty()) {
      return false;
    }
    for (String rel : under) {
      boolean any = false;
      for (String seg : split(rel, ".")) {
        if (seg.contains(":") && List.of("extension", "modifierExtension").contains(split(seg, ":").get(0))) {
          any = true;
        }
      }
      if (!any) {
        return false;
      }
    }
    return true;
  }

  List<Map<String, Object>> leafExtensions(String eid, boolean inside) {
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> x : els) {
      String xid = id(x);
      String path = str(x.get("path"));
      // a choice drawn as its one type slice carries that slice's extensions
      boolean under = xid.startsWith(eid + ".") || eid.endsWith("[x]") && xid.startsWith(eid + ":");
      if (!(under && isSlice(xid) && (path.endsWith(".extension") || path.endsWith(".modifierExtension"))
        && !used.contains(xid) && visible(x))) {
        continue;
      }
      List<String> anc = ancestors(xid, eid);
      boolean ok = true;
      for (String a : anc) {
        // not under a type slice of a type the choice no longer allows
        if (eq(get(byIdOr(a), "max"), "0") || prohibited(byIdOr(a))) {
          ok = false;
        }
      }
      // an extension inside a resource held inline, as a Bundle entry's, is that resource's own, unless this profile adds it
      if (ok && !diff.contains(xid)) {
        List<String> within = new ArrayList<>();
        within.add(eid);
        within.addAll(Py.tail(anc, 1));
        for (String a : within) {
          if (resourceTypes(types(byIdOr(a)))) {
            ok = false;
            break;
          }
        }
      }
      for (String a : Py.tail(anc, 1)) {
        if (isSlice(a) && List.of("extension", "modifierExtension").contains(split(last(a, "."), ":").get(0))) {
          ok = false;
        }
      }
      // the same extension on a choice and on its type slice is one
      if (ok && xid.startsWith(eid + ":")) {
        int dot = xid.indexOf('.', eid.length());
        String twin = eid + (dot < 0 ? xid.substring(xid.length() - 1) : xid.substring(dot));
        Map<String, Object> te = byId.get(twin);
        if (te == null) {
          te = new LinkedHashMap<>();
          te.put("id", "");
          te.put("path", "");
        }
        if (visible(te)) {
          ok = false;
        }
      }
      if (!ok) {
        continue;
      }
      Map<String, Object> n = node(xid);
      // optional when anything from it up to where it is drawn is, and repeating when any of that repeats: inside eid's group, or beside eid
      if (T(n.get("card"))) {
        String stop = inside ? eid : parentId(eid);
        n.put("card", effectiveCard(xid, stop));
        // under a repeating part it is also given per repetition, e.g. 1..1 per line, and under an optional one per
        // occurrence, as a code required whenever a city is given
        String cur = xid;
        String rootId = id(els.get(0));
        while (T(parentId(cur)) && !parentId(cur).equals(stop) && !parentId(cur).equals(rootId)) {
          String par = parentId(cur);
          Map<String, Object> pe = byIdOr(par);
          if (!isSlice(cur) && (!eq(get(pe, "max", "1"), "1") || num(pe, "min", 1) < 1 && min1(x))) {
            String each = effectiveCard(xid, par);
            if (!each.equals(n.get("card"))) {
              String per = str(label(pe));
              // a slice named as a proper noun keeps its case, as per Hebrew
              boolean keep = !isLower(head(from(per, 1), 1)) || isSlice(par) && isUpper(head(str(get(pe, "sliceName", "")), 1));
              n.put("each", each);
              n.put("per", keep ? per : lower(head(per, 1)) + from(per, 1));
            }
            break;
          }
          cur = par;
        }
      }
      String ownerId = parentId(parentId(xid));
      String[] p = rpartition(ownerId, ".");
      String head = p[0];
      String lastSeg = split(p[2], ":").get(0);
      if (lastSeg.equals("value") || (lastSeg.equals("value[x]") && List.of("extension", "modifierExtension").contains(split(last(head, "."), ":").get(0)))) {
        ownerId = head;
      }
      List<String> os = split(last(ownerId, "."), ":");
      String owner = byId.containsKey(ownerId) ? str(label(byId.get(ownerId))) : str(or(labels.get(ownerId), humanize(os.get(os.size() - 1))));
      // one on a part of a part of a field drawn beside it also names that field, e.g. Category display translation
      if (!inside && byId.containsKey(eid) && ownerId.startsWith(eid) && count(sub("^:[^.]*", "", ownerId.substring(eid.length())), ".") > 1) {
        String field = sub(" \\([^()]*\\)$", "", str(label(byId.get(eid))));
        owner = field + " " + (isLower(head(from(owner, 1), 1)) ? lower(head(owner, 1)) + from(owner, 1) : owner);
      }
      if (!labels.containsKey(xid)) {
        n.put("label", ownedLabel(owner, n, x));
      }
      out.add(n);
    }
    return out;
  }

  /** An extension's label with its owner's in front, e.g. 'Birth date accuracy indicator', unless it already names it. */
  String ownedLabel(String owner, Map<String, Object> n, Map<String, Object> x) {
    String label = str(n.get("label"));
    owner = sub(" \\([^()]*\\)$", "", owner);
    if (lower(owner).equals(lower(label))) {
      String kind = KIND_WORDS.getOrDefault(str(n.get("type")), "detail");
      List<String> ow = splitWs(lower(owner));
      return owner + " " + (ow.get(ow.size() - 1).equals(kind) ? "extension" : kind);
    }
    List<String> ow = splitWs(lower(owner));
    List<String> lw = splitWs(lower(label));
    String own = str(get(x, "short", "")) + " " + str(get(x, "definition", ""));
    // a German extension names what it holds in full, its owner being implied
    Set<String> said = new HashSet<>();
    for (String w : findall("\\w+", own)) {
      said.add(fold(w, true));
    }
    boolean german = GERMAN.matcher(own).find();
    for (String w : lw) {
      if (len(w) > 3 && !said.contains(fold(w)) && !said.contains(fold(w, true))) {
        german = false;
      }
    }
    if (lower(label).contains(lower(owner)) || german || nativeName(x, ow, lw)) {
      return label;
    }
    int overlap = 0;
    for (int k = Math.min(ow.size(), lw.size()); k > 0; k--) {
      if (ow.subList(ow.size() - k, ow.size()).equals(lw.subList(0, k))) {
        overlap = k;
        break;
      }
    }
    if (overlap == 0) {
      for (String w : lw) {
        if (len(w) > 3 && ow.contains(w)) {
          return label;
        }
      }
    }
    List<String> ls = splitWs(label);
    String rest = String.join(" ", ls.subList(Math.min(overlap, ls.size()), ls.size()));
    if (rest.isEmpty()) {
      return label;
    }
    return owner + " " + (isLower(head(from(rest, 1), 1)) ? lower(head(rest, 1)) + from(rest, 1) : rest);
  }

  /**
   * Whether an extension on an element is named in the guide's own language, not English, so the element's English name is not put in front:
   * its texts are in that language, or its profile's in a Romance one, and say its name but not the element's (Comunas on city), or the
   * profile is German and neither its texts nor its definition's name say it (Strasse on line, an iso21090-ADXP-streetName).
   */
  boolean nativeName(Map<String, Object> x, List<String> ow, List<String> lw) {
    String ownerId = parentId(parentId(id(x)));
    if (List.of("value", "value[x]").contains(split(rpartition(ownerId, ".")[2], ":").get(0))) {
      ownerId = rpartition(ownerId, ".")[0];
    }
    if (rpartition(ownerId, ".")[2].contains(":")) {
      return false;
    }
    List<String> tx = new ArrayList<>();
    tx.add(str(or(x.get("short"), "")));
    tx.add(str(or(x.get("definition"), "")));
    for (Object t : extTexts(x)) {
      tx.add(str(t));
    }
    String texts = String.join(" ", tx);
    Set<String> said = new HashSet<>();
    for (String w : findall("\\w+", texts)) {
      said.add(fold(w, false));
      said.add(fold(w, true));
    }
    Set<String> names = new HashSet<>();
    for (Map<String, Object> t : maps(x, "type")) {
      for (Object p : list(t, "profile")) {
        for (String w : splitName(rpartition(split(str(p), "|").get(0), "/")[2])) {
          names.add(fold(w));
        }
      }
    }
    List<String> lng = new ArrayList<>();
    for (String w : lw) {
      if (len(w) > 3) {
        lng.add(fold(w));
      }
    }
    if (lng.isEmpty()) {
      return false;
    }
    String profile = str(or(sd.get("title"), "")) + " " + str(or(sd.get("description"), ""));
    if ((FOREIGN.matcher(texts).find() || ROMANCE.matcher(profile).find()) && said.containsAll(lng)
      && ow.stream().noneMatch(w -> len(w) > 3 && said.contains(fold(w)))) {
      return true;
    }
    if (!GERMAN.matcher(profile).find()) {
      return false;
    }
    for (String w : lng) {
      if (said.contains(w) || names.contains(w)) {
        return false;
      }
    }
    return true;
  }

  List<String> ancestors(String eid, String stop) {
    List<String> chain = new ArrayList<>();
    String cur = eid;
    while (T(cur) && !cur.equals(stop)) {
      chain.add(cur);
      cur = parentId(cur);
    }
    return chain;
  }

  Object label(Map<String, Object> e) {
    String eid = id(e);
    String lastSeg = last(eid, ".");
    if (T(labels.get(eid)) || labelLike(e.get("label"))) {
      return T(labels.get(eid)) ? labels.get(eid) : strip(str(e.get("label")));
    }
    String typed = typeSliceLabel(lastSeg, e);
    if (T(typed) || !lastSeg.contains(":")) {
      String tc = typedChoice(lastSeg, e);
      return words(acronyms(T(typed) ? typed : humanize(T(tc) ? tc : lastSeg), get(e, "short", "")), e);
    }
    return words(sliceLabel(e, split(lastSeg, ":").get(1)), e);
  }

  /**
   * A label with run-together type names split (Careteam) and acronyms cased as the guide writes them (Gfe as GFE), unless the element's own
   * texts write the word plainly (post office box, though POST is an acronym elsewhere).
   */
  String words(String label, Map<String, Object> e) {
    Map<String, String> types = b.typeNames();
    List<String> texts = new ArrayList<>();
    for (Object x : Arrays.asList(e.get("short"), e.get("definition"), e.get("comment"))) {
      if (x instanceof String) {
        texts.add((String) x);
      }
    }
    Set<String> plainWords = new HashSet<>();
    for (String w : findall("[A-Za-z]+", String.join(" ", texts))) {
      if (isLower(w) || isLower(w.substring(1))) {
        plainWords.add(fold(w));
      }
    }
    Map<String, String> cases = b.acronymCase();
    List<String> out = new ArrayList<>();
    Map<String, String> brands = b.brands();
    List<String> ws = new ArrayList<>(split(label, " "));
    // a name the guide writes run together after a letter, split by its capitals (IClaim as I claim), as it writes it (iClaim)
    for (int k = 0; k < ws.size() - 1; k++) {
      if (len(ws.get(k)) == 1 && brands.containsKey(fold(ws.get(k) + ws.get(k + 1))) && isAlpha(ws.get(k)) && isAlpha(ws.get(k + 1))) {
        ws.set(k, brands.get(fold(ws.get(k) + ws.get(k + 1))));
        ws.set(k + 1, "");
      }
    }
    ws.removeIf(String::isEmpty);
    for (int i = 0; i < ws.size(); i++) {
      String w = ws.get(i);
      String k = fold(w);
      if (isAlpha(w) && upperCount(w) <= 1) {
        if (types.containsKey(k)) {
          List<String> parts = splitName(types.get(k));
          List<String> o = new ArrayList<>();
          for (int j = 0; j < parts.size(); j++) {
            o.add(i == 0 && j == 0 && isUpper(head(w, 1)) ? parts.get(j) : lower(parts.get(j)));
          }
          w = String.join(" ", o);
        } else if (cases.containsKey(k) && !plainWords.contains(k)) {
          w = cases.get(k);
        }
      }
      out.add(w);
    }
    return String.join(" ", out);
  }

  /** A short text or title that reads as the name of a slice: a few words, not a sentence, a code list or the element's base text. */
  boolean nameLike(Object textO, Map<String, Object> e) {
    String text = strip(str(plain(T(textO) ? textO : "")));
    Map<String, Object> sliced = byIdOr(parentId(id(e)));
    if (text.isEmpty() || splitWs(text).size() > 6 || len(text) > 50 || !fullmatch("[" + LATIN + " '()/-]+", text)
      || search("\\b(?:SHALL|SHOULD|MAY|MUST)\\b|^\\(", text) || IDENTIFIER.matcher(text).lookingAt()) {
      return false;
    }
    String k = textKey(text);
    return !b.generic(types(e)).contains(k) && !k.equals(textKey(sliced.get("short"))) && !k.equals(textKey(sliced.get("definition")));
  }

  /** A slice's label from its name, spelled the way its short text, extension or datatype profile title, or fixed code's display spells it. */
  String sliceLabel(Map<String, Object> e, String name) {
    List<String> words = splitName(name);
    String path = str(e.get("path"));
    // a slice named for the guide's id prefix, as us-core, says nothing of its own
    boolean bare = b.idPrefixes().contains(fold(name));
    if (words.size() > 1 && List.of("extension", "ext").contains(fold(words.get(words.size() - 1))) && (path.endsWith(".extension") || path.endsWith(".modifierExtension"))) {
      words = words.subList(0, words.size() - 1);
    }
    if (words.size() > 1 && (fold(words.get(0)).equals("ext") || fold(words.get(0)).equals(fold(rpartition(path, ".")[2])))) {
      words = words.subList(1, words.size());
    }
    // a prefix most of the guide's ids share is kept in capitals when short (US, NHS), else dropped (krcore, usdf)
    for (int k = words.size() - 1; k > 0; k--) {
      String head = fold(String.join("", words.subList(0, k)));
      if (b.idPrefixes().contains(head) && !head.equals(fold(str(get(sd, "type", ""))))) {
        if (len(head) <= 3) {
          List<String> nw = new ArrayList<>();
          for (String w : words.subList(0, k)) {
            nw.add(upper(w));
          }
          nw.addAll(words.subList(k, words.size()));
          words = nw;
        } else if (words.size() - k > 1) {
          words = words.subList(k, words.size());
        }
        break;
      }
    }
    String shortS = str(get(e, "short", ""));
    String fallback = acronyms(humanize(String.join(" ", words)), shortS, true);
    List<Object[]> shown = new ArrayList<>();
    for (Map<String, Object> c : fixedCodings(e)) {
      shown.add(new Object[] {c, dispOr(c.get("display"), c.get("system"), c.get("code"))});
    }
    for (Object[] cd : shown) {
      Map<String, Object> c = M(cd[0]);
      if (T(cd[1]) && fold(str(c.get("code"))).equals(fold(name)) && labelLike(cd[1])) {
        String d = str(cd[1]);
        return sentence(eq(c.get("system"), "http://snomed.info/sct") ? sub(" \\([^()]*\\)$", "", d) : d, GERMAN.matcher(d).find());
      }
    }
    String ownName = fold(rpartition(path, ".")[2]);
    // a word that only abbreviates the element's own name, as Cat in category:VSCat, need not be in a code's display
    List<List<String>> trimmed = new ArrayList<>();
    if (words.size() > 1) {
      List<Object[]> cands = List.of(new Object[] {words.subList(0, words.size() - 1), words.get(words.size() - 1)},
        new Object[] {words.subList(1, words.size()), words.get(0)});
      for (Object[] wc : cands) {
        String fw = fold((String) wc[1]);
        if (3 <= len(fw) && len(fw) < len(ownName) && ownName.startsWith(fw)) {
          trimmed.add((List<String>) wc[0]);
        }
      }
    }
    List<Object[]> texts = new ArrayList<>();
    texts.add(new Object[] {shortS, words, false});
    texts.add(new Object[] {str(get(or(extSd(e), new LinkedHashMap<>()), "title", "")), words, false});
    for (Object[] cd : shown) {
      if (T(cd[1])) {
        texts.add(new Object[] {str(cd[1]), words, true});
        for (List<String> ws : trimmed) {
          texts.add(new Object[] {str(cd[1]), ws, true});
        }
      }
    }
    for (boolean[] mode : new boolean[][] {{false, false}, {true, false}, {false, true}}) {
      boolean abbrev = mode[0];
      boolean initials = mode[1];
      for (Object[] tw : texts) {
        String text = (String) tw[0];
        List<String> ws = (List<String>) tw[1];
        boolean display = (Boolean) tw[2];
        // abbreviations are spelled out only by the element's own texts, an acronym only by a code's display (VS by Vital Signs)
        Map<String, String> caps = new HashMap<>();
        for (String w : ws) {
          if (len(w) > 1 && isUpper(w)) {
            caps.put(fold(w), w);
          }
        }
        if (abbrev && (display || !caps.isEmpty()) || initials && !display && !ws.isEmpty() && caps.containsKey(fold(ws.get(0)))) {
          continue;
        }
        String found = spelled(ws, text, abbrev, initials);
        if (T(found)) {
          String label;
          if (!found.contains(" ") && !found.contains("-") && search("[a-z][A-Z]|[A-Z]{2}[a-z]", found)) {
            label = acronyms(humanize(found), text, true);
          } else {
            label = sentence(found, GERMAN.matcher(text).find());
          }
          label = sub("[^\\W_]+", m -> caps.getOrDefault(fold(m.group()), m.group()), label);
          if (lower(label).equals(lower(fallback))) {
            List<String> ls = splitWs(label);
            List<String> fs = splitWs(fallback);
            List<String> out = new ArrayList<>();
            for (int i = 0; i < Math.min(ls.size(), fs.size()); i++) {
              String a = ls.get(i);
              String bb = fs.get(i);
              out.add(upperCount(a) > 1 ? a : upperCount(bb) > upperCount(a) ? bb : a);
            }
            label = String.join(" ", out);
          }
          return label;
        }
      }
    }
    // words of the name that none of its texts say, such as Il and Enc in enc-il-id, give way to its own title or short
    Object title = types(e).equals(List.of("Extension")) ? get(or(extSd(e), new LinkedHashMap<>()), "title") : null;
    Map<String, Object> sliced = byId.get(parentId(id(e)));
    List<Object> saidTexts = new ArrayList<>(Arrays.asList(shortS, e.get("definition"), e.get("comment"), title, sliced != null ? label(sliced) : ""));
    saidTexts.addAll(extTexts(e));
    for (Object[] cd : shown) {
      saidTexts.add(cd[1]);
    }
    List<String> saidStrs = new ArrayList<>();
    for (Object x : saidTexts) {
      if (x instanceof String) {
        saidStrs.add((String) x);
      }
    }
    Set<String> said = new HashSet<>();
    for (String w : findall("[" + LATIN + "]+", String.join(" ", saidStrs))) {
      said.add(fold(w));
    }
    for (String t : b.typeNames().values()) {
      for (String w : splitName(t)) {
        said.add(fold(w));
      }
    }
    Set<String> stems = new HashSet<>();
    for (String w : said) {
      if (w.endsWith("s")) {
        stems.add(w.substring(0, w.length() - 1));
      }
      if (w.endsWith("es")) {
        stems.add(w.substring(0, w.length() - 2));
      }
    }
    said.addAll(stems);
    Set<String> known = new HashSet<>();
    for (String w : ACRONYMS.values()) {
      known.add(fold(w));
    }
    for (String w : ABBREVIATIONS.values()) {
      known.add(fold(w));
    }
    // a long word is a word of its own, though a text spells a longer one (Antagonist, Antagonistensituation)
    // and so is one the texts join to part of the next, as Teil in TeilSummen (Teilsumme), unlike max in maxOccurs
    List<String> ws = new ArrayList<>();
    for (String w : findall("[" + LATIN + "]+", humanize(String.join(" ", words)))) {
      ws.add(fold(w));
    }
    List<String> odd = new ArrayList<>();
    for (int i = 0; i < ws.size(); i++) {
      String w = ws.get(i);
      if (said.contains(w) || known.contains(w) || isDigit(w) || len(w) > 5) {
        continue;
      }
      if (i + 1 < ws.size()) {
        String part = w + head(ws.get(i + 1), 3);
        String whole = w + ws.get(i + 1);
        if (said.stream().anyMatch(x -> x.startsWith(part)) && said.stream().noneMatch(x -> x.startsWith(whole))) {
          continue;
        }
      }
      odd.add(w);
    }
    // and so is an English abbreviation whose word the texts do not say, as proc in docProc for 'País de procedencia del documento'
    for (String w : words) {
      String fw = fold(w);
      if (ABBREVIATIONS.containsKey(fw) && !said.contains(fold(ABBREVIATIONS.get(fw))) && !fold(ABBREVIATIONS.get(fw)).equals(fw)) {
        odd.add(fw);
      }
    }
    // such a slice, or one named for the guide's prefix, takes the display of the one code it fixes (Survey for EscCat)
    // in the slice name's script, its own among its siblings, and saying the name's longer words but the element's and resource's
    List<Object[]> lone = new ArrayList<>();
    for (Object[] cd : shown) {
      if (T(cd[1])) {
        lone.add(cd);
      }
    }
    if ((!odd.isEmpty() || bare) && lone.size() == 1 && labelLike(lone.get(0)[1]) && search("[A-Za-z\u00c0-\u024f]", str(lone.get(0)[1]))) {
      String d = str(lone.get(0)[1]);
      Map<String, Object> c = M(lone.get(0)[0]);
      Set<String> dw = new HashSet<>();
      for (String x : findall("[" + LATIN + "]+", d)) {
        dw.add(fold(x));
      }
      boolean says = true;
      for (String w : ws) {
        if (len(w) > 5 && !w.equals(ownName) && !w.equals(fold(str(get(sd, "type", "")))) && !dw.contains(w)) {
          says = false;
        }
      }
      boolean mine = true;
      for (Map<String, Object> o : kidsOf(parentId(id(e)))) {
        if (isSlice(id(o)) && !id(o).equals(id(e))) {
          for (Map<String, Object> x : fixedCodings(o)) {
            if (eq(x.get("system"), c.get("system")) && eq(x.get("code"), c.get("code"))) {
              mine = false;
            }
          }
        }
      }
      if (says && mine) {
        return sentence(eq(c.get("system"), "http://snomed.info/sct") ? sub(" \\([^()]*\\)$", "", d) : d, GERMAN.matcher(d).find());
      }
    }
    if (!odd.isEmpty()) {
      Set<Object> taken = new HashSet<>();
      for (Map<String, Object> c : kidsOf(parentId(id(e)))) {
        if (isSlice(id(c)) && !id(c).equals(id(e))) {
          taken.add(c.get("short"));
          taken.add(get(or(extSd(c), new LinkedHashMap<>()), "title"));
        }
      }
      // or the resource type a slice by type holds, as Operation outcome for entry-oo
      Set<Object> held = new LinkedHashSet<>();
      for (Object d : list(get(or(sliced, EMPTY), "slicing", new LinkedHashMap<>()), "discriminator")) {
        Object p = get(d, "path");
        if (in(get(d, "type"), List.of("type", "profile")) && p instanceof String) {
          for (Object t : list(byIdOr(id(e) + "." + p), "type")) {
            held.add(get(t, "code"));
          }
        }
      }
      String typed = held.size() == 1 && !held.contains(null) ? humanize(str(held.iterator().next())) : null;
      for (Object text : Arrays.asList(typed, title, shortS)) {
        if (nameLike(text, e) && !taken.contains(text)) {
          boolean all = true;
          for (String w : odd) {
            if (!abbreviates(w, str(text))) {
              all = false;
              break;
            }
          }
          if (all) {
            return nameText(text);
          }
        }
      }
    }
    return fallback;
  }

  /**
   * The short of the coding slice that fixes a code, as the code's name when nothing else gives one; not a short that only repeats the coding's
   * own, the slice name or the code.
   */
  String sliceShort(String eid, Object code) {
    for (String base : List.of(eid, eid + ".concept")) {
      Object plainShort = get(byIdOr(base + ".coding"), "short");
      for (Map<String, Object> ce : kidsOf(base + ".coding")) {
        if (!isSlice(id(ce)) || eq(ce.get("max"), "0")) {
          continue;
        }
        Object fv = fixedValue(ce);
        Object c = fv instanceof Map ? get(fv, "code") : fixedValue(byId.get(id(ce) + ".code"));
        if (!eq(c, code)) {
          continue;
        }
        Object sh = ce.get("short");
        if (sh instanceof String && T(strip((String) sh)) && !eq(sh, plainShort) && !eq(sh, code) && !eq(sh, ce.get("sliceName"))
          && !sh.equals("Code defined by a terminology system")) {
          return strip((String) sh);
        }
      }
    }
    return null;
  }

  /** Codes a slice fixes, on itself, its codings or its code (a component or section slice). */
  List<Map<String, Object>> fixedCodings(Map<String, Object> e) {
    List<Map<String, Object>> out = new ArrayList<>();
    // and on the part its slicing tells slices apart by, as category in adjudication:medicalmanagement
    List<String> eids = new ArrayList<>(List.of(id(e), id(e) + ".code"));
    for (Object d : list(or(get(byIdOr(parentId(id(e))), "slicing"), new LinkedHashMap<>()), "discriminator")) {
      Object p = get(d, "path");
      if (p instanceof String && fullmatch("[A-Za-z]+", (String) p) && !p.equals("code") && !p.equals("coding")) {
        eids.add(id(e) + "." + p);
      }
    }
    for (String eid : eids) {
      Object fv = fixedValue(byId.get(eid));
      if (fv instanceof Map) {
        for (Object c : has(fv, "code") ? listOf(fv) : list(fv, "coding")) {
          if (c instanceof Map && get(c, "code") instanceof String) {
            out.add(M(c));
          }
        }
      }
      out.addAll(childFixed(eid, false));
    }
    List<Map<String, Object>> res = new ArrayList<>();
    Set<K> seen = new HashSet<>();
    for (Map<String, Object> c : out) {
      if (seen.add(new K(c.get("system"), c.get("code")))) {
        res.add(c);
      }
    }
    return res;
  }

  Map<String, Object> base(Map<String, Object> e, String typ) {
    String eid = id(e);
    Object shortO = get(e, "short", "");
    Object label = label(e);
    Object desc = descs.get(eid);
    if (!T(desc)) {
      desc = description(e, label);
    }
    Map<String, Object> n = dict("label", label, "type", typ, "card", str(get(e, "min", 0L)) + ".." + str(get(e, "max", "*")), "path", eid, "desc", desc);
    if (T(e.get("mustSupport"))) {
      n.put("ms", true);
      // what its obligations ask of systems, which the Must Support mark then explains
      if (T(obligations.get(eid))) {
        n.put("obl", new ArrayList<>(obligations.get(eid)));
      }
    }
    if (T(e.get("isModifier")) && isSlice(eid) && str(e.get("path")).endsWith(".modifierExtension")) {
      // a modifier extension can change what the record means, e.g. a stop that is only a plan
      n.put("modifier", true);
    }
    if (everything && technical(e)) {
      n.put("tech", true);
    }
    Object system = fixedValue(byId.get(eid + ".system"));
    if (!(system instanceof String) && fixedValue(e) instanceof Map) {
      system = M(fixedValue(e)).get("system");
    }
    if (!typ.equals("group")) {
      String fs = String.join(", ", fixedSystems(e));
      system = !fs.isEmpty() ? fs : system;
    }
    if (system instanceof String && T(system)) {
      n.put("system", system);
    }
    List<Object> defs = new ArrayList<>();
    defs.add(e.get("definition"));
    List<String> xt = extTexts(e);
    defs.addAll(xt.subList(Math.min(1, xt.size()), Math.min(3, xt.size())));
    Object definition = null;
    Set<String> heldT = null;
    for (Object d : defs) {
      if (T(textKey(d)) && !b.generic(types(e)).contains(textKey(d))) {
        if (heldT == null) {
          heldT = heldTexts(e);
        }
        if (!heldT.contains(textKey(d))) {
          definition = d;
          break;
        }
      }
    }
    String def = re("^(?:ext|extension)\\s*:\\s*", Pattern.CASE_INSENSITIVE).matcher(tidyText(definition)).replaceFirst("");
    if (T(def) && !eq(def, shortO) && !CODE_LIST.matcher(def).lookingAt() && !PLACEHOLDER_TEXTS.contains(textKey(def))) {
      n.put("def", def);
    }
    if (typ.equals("group")) {
      String ex = exampleValue(eid);
      if (T(ex)) {
        n.put("ex", ex);
      }
    }
    return n;
  }

  /** An extension's short, description and definition from its own definition, then its value's short. */
  List<String> extTexts(Map<String, Object> e) {
    if (!typeCodes(e).equals(List.of("Extension"))) {
      return new ArrayList<>();
    }
    Map<String, Object> ext = or(extSd(e), new LinkedHashMap<>());
    List<Map<String, Object>> xels = elements(ext, "snapshot");
    Map<String, Object> root = !xels.isEmpty() ? xels.get(0) : new LinkedHashMap<>();
    List<String> out = new ArrayList<>();
    Map<String, Object> value = or(byId.get(id(e) + ".value[x]"), new LinkedHashMap<>());
    for (Object x : Arrays.asList(root.get("short"), ext.get("description"), root.get("definition"), value.get("short"), value.get("definition"))) {
      out.add(x instanceof String ? (String) x : "");
    }
    return out;
  }

  /** The element of the base resource that an element of the profile constrains. */
  Map<String, Object> coreElement(Map<String, Object> e) {
    String path = str(or(get(or(e.get("base"), new LinkedHashMap<>()), "path"), e.get("path"), ""));
    String res = split(path, ".").get(0);
    Map<Object, Map<String, Object>> m = b.coreEls.get(res);
    if (m == null) {
      m = new HashMap<>();
      Map<String, Object> csd = or(b.sdByUrl("http://hl7.org/fhir/StructureDefinition/" + res), new LinkedHashMap<>());
      for (Map<String, Object> x : maps(get(csd, "snapshot", new LinkedHashMap<>()), "element")) {
        m.putIfAbsent(x.get("path"), x);
      }
      b.coreEls.put(res, m);
    }
    return or(m.get(path), new LinkedHashMap<>());
  }

  /** A text of an element and whether it is the element's own rather than its binding's or base's. */
  record DescText(String text, boolean own) {}

  /**
   * The texts that say more than the label (and `said`, such as a fixed value), best first: not base boilerplate, a bare code list, an
   * identifier, an element path or the extension's name, nor text in another language; each with whether it is the element's own rather than its
   * binding's or base's.
   */
  List<DescText> descTexts(Map<String, Object> e, Object label, List<Object> said) {
    String shortS = str(or(e.get("short"), ""));
    String definition = str(or(e.get("definition"), ""));
    Map<String, Object> ext = typeCodes(e).equals(List.of("Extension")) ? or(extSd(e), new LinkedHashMap<>()) : new LinkedHashMap<>();
    Set<String> held = heldTexts(e);
    Set<String> titles = new HashSet<>();
    for (Object x : Arrays.asList(label, ext.get("title"), ext.get("name"))) {
      if (x instanceof String) {
        titles.add(textKey(x));
      }
    }
    Set<String> skip = new HashSet<>(b.generic(types(e)));
    skip.addAll(held);
    skip.addAll(titles);
    for (Object x : said) {
      if (x instanceof String) {
        skip.add(textKey(x));
      }
    }
    // and the extension's name in its address, alone or after a prefix in capitals, as 'MII EX Biobank Einstellung Blutversorgung' for
    // .../EinstellungBlutversorgung (not 'Birth date accuracy indicator' for .../date-accuracy-indicator)
    List<String> names = new ArrayList<>();
    for (Map<String, Object> t : maps(e, "type")) {
      if (eq(t.get("code"), "Extension")) {
        for (Object u : list(t, "profile")) {
          names.add(fold(rpartition(rstrip(split(str(u), "|").get(0), "/"), "/")[2], true));
        }
      }
    }
    java.util.function.Predicate<String> namedExt = x -> {
      if (splitWs(x).size() > 6) {
        return false;
      }
      String fx = fold(x, true);
      for (String m : names) {
        if (T(m) && (fx.equals(m) || len(m) >= 8 && fx.endsWith(m) && search("\\b[A-Z]{2,}\\b", x))) {
          return true;
        }
      }
      return false;
    };
    Map<String, Object> core = !types(e).equals(List.of("Extension")) ? coreElement(e) : new LinkedHashMap<>();
    // a short that is a code list or in another script than the definition gives way to the definition,
    // unless the profile wrote the short, naming the element before the list, and left the definition as the base resource has it
    Matcher namedList = re("[^|\uff5c:\uff1a]+[:\uff1a]\\s+(.+)").matcher(shortS);
    boolean ownShort = namedList.lookingAt() && CODE_LIST.matcher(namedList.group(1)).lookingAt()
      && textKey(definition).equals(textKey(core.get("definition"))) && !textKey(shortS).equals(textKey(core.get("short")));
    boolean swap = search(" \\| |\uff5c", shortS) && !ownShort || foreignScript(shortS) && !foreignScript(definition);
    List<Object> order = swap ? List.of(definition, shortS) : List.of(shortS, definition);
    int shortAt = swap ? 1 : 0;
    // when the profile's own texts say nothing, its binding's description or the base resource's
    List<Object> own = new ArrayList<>(order);
    own.addAll(extTexts(e));
    List<Object> all = new ArrayList<>(own);
    // (not for a resource held inline, as a Bundle entry's: its base texts say only that it is a resource)
    all.add(get(or(e.get("binding"), new LinkedHashMap<>()), "description"));
    if (held.isEmpty()) {
      all.addAll(Arrays.asList(core.get("short"), core.get("definition")));
    }
    List<Object[]> out = new ArrayList<>();
    for (int k = 0; k < all.size(); k++) {
      Object r = all.get(k);
      String raw = k == shortAt ? shortS : r instanceof String ? leadSentence((String) r, titles) : "";
      String x = tidyText(raw);
      Matcher tag = LANG_TAG.matcher(x);
      boolean tagged = tag.lookingAt();
      int at = tagged ? tag.end() : 0;
      Matcher nm = re("(?:ext|extension)\\s*:\\s*", Pattern.CASE_INSENSITIVE).matcher(x.substring(at));
      boolean isNamed = nm.lookingAt();
      x = x.substring(at + (isNamed ? nm.end() : 0));
      x = CODE_LIST.matcher(x).lookingAt() ? x : CODE_LIST_AROUND.matcher(x).replaceAll("");
      // a cross-version extension's title is the other version's short text, so says more than a name
      boolean xver = match("R\\d[A-Z]?:", strip(raw)) != null;
      String key = textKey(x);
      String bare = sub("^(?:ext|extension) | extension$", "", key);
      boolean skipped = skip.contains(key) || skip.contains(bare) || PLACEHOLDER_TEXTS.contains(key) || PLACEHOLDER_TEXTS.contains(bare);
      if (T(key) && !skipped && !CODE_LIST.matcher(x).lookingAt() && !IDENTIFIER.matcher(x).lookingAt() && !echoedName(x) && !namedExt.test(x)
        && (xver || !skip.contains(textKey(raw)))) {
        // text marked as in another language than the views', and an extension's 'Extension: Its Title' or title, come last
        boolean caps = true;
        for (String w : findall("[^\\W\\d_]{4,}", x)) {
          if (!Character.isUpperCase(w.codePointAt(0))) {
            caps = false;
          }
        }
        boolean titled = isNamed && caps || xver && skip.contains(textKey(raw));
        boolean foreign = foreignScript(x) || tagged && !sameLang(tag.group(1), LANG.get());
        out.add(new Object[] {foreign, titled, k >= own.size(), x});
      }
    }
    out.sort((p, q) -> {
      int c = Boolean.compare((Boolean) p[2], (Boolean) q[2]);
      if (c == 0) {
        c = Boolean.compare((Boolean) p[0], (Boolean) q[0]);
      }
      return c != 0 ? c : Boolean.compare((Boolean) p[1], (Boolean) q[1]);
    });
    List<DescText> res = new ArrayList<>();
    for (Object[] o : out) {
      res.add(new DescText((String) o[3], !(Boolean) o[2]));
    }
    return res;
  }

  /**
   * A text's first sentence, or its second when the first only repeats the label or title (titles, textKeys), as in 'Long Term Condition
   * Indicator. A long term condition can be defined as ...'; not when it is base boilerplate, whose second sentence is too.
   */
  static String leadSentence(String text, Set<String> titles) {
    String head = firstSentence(text);
    String flat = String.join(" ", splitWs(text));
    if (titles.contains(textKey(tidyText(head))) && flat.startsWith(head) && T(strip(flat.substring(head.length())))) {
      String second = firstSentence(strip(flat.substring(head.length())));
      return T(second) ? second : head;
    }
    return head;
  }

  /** The first text that says more than the label (and `said`, such as a fixed value). */
  String description(Map<String, Object> e, Object label) {
    return description(e, label, List.of());
  }

  String description(Map<String, Object> e, Object label, List<Object> said) {
    List<DescText> ts = descTexts(e, label, said);
    return ts.isEmpty() ? "" : ts.get(0).text();
  }

  private static int strictness(Object binding) {
    return STRICT.indexOf(str(get(binding, "strength", "example")));
  }

  private static List<Object> typeCodes(Map<String, Object> e) {
    List<Object> out = new ArrayList<>();
    for (Map<String, Object> t : maps(e, "type")) {
      out.add(t.get("code"));
    }
    return out;
  }

  private static Object[] firstFixed(Object x) {
    if (x instanceof Map) {
      for (Map.Entry<String, Object> en : M(x).entrySet()) {
        if (en.getKey().startsWith("fixed") || en.getKey().startsWith("pattern")) {
          return new Object[] {en.getKey(), en.getValue()};
        }
      }
    }
    return null;
  }

  private static boolean hasCode(Object fv) {
    for (Object c : asListOf(get(fv, "coding", listOf(fv)))) {
      if (has(c, "code")) {
        return true;
      }
    }
    return false;
  }

  Map<String, Object> leaf(Map<String, Object> e) {
    String eid = id(e);
    List<String> types = types(e);
    String part = types.size() == 1 ? PART_BINDING.get(types.get(0)) : null;
    Map<String, Object> binding = (Map<String, Object>) or(e.get("binding"), new LinkedHashMap<>());
    Object partB = part != null ? get(byIdOr(eid + "." + part), "binding") : null;
    if (T(partB) && T(get(partB, "valueSet")) && strictness(partB) <= strictness(binding)) {
      binding = M(partB);
    }
    // a code or reference the profile limits to one of them: a code (reference 0..0) or a link (concept 0..0)
    String kind = null;
    if (types.equals(List.of("CodeableReference"))) {
      for (String[] kp : new String[][] {{"link", "concept"}, {"coded", "reference"}}) {
        if (eq(get(byIdOr(eid + "." + kp[1]), "max"), "0")) {
          kind = kp[0];
          break;
        }
      }
    }
    // the concept of a code or reference is where its codings are
    String cc = types.equals(List.of("CodeableReference")) ? eid + ".concept" : eid;
    // a binding on CodeableConcept.coding binds every coding, so the concept as a whole
    Map<String, Object> codingB = or(M(get(byIdOr(cc + ".coding"), "binding")), M(get(byIdOr(cc + ".coding.code"), "binding")), new LinkedHashMap<>());
    List<Object[]> kept = new ArrayList<>();
    if (T(codingB.get("valueSet")) && (!T(binding.get("valueSet")) || strictness(codingB) <= strictness(binding))) {
      // the concept's own value set, if another, binds it still, beside the one every coding is from
      String own = split(str(get(binding, "valueSet", "")), "|").get(0);
      if (!eq(get(binding, "strength", "example"), "example") && !own.isEmpty() && !own.equals(split(str(codingB.get("valueSet")), "|").get(0))) {
        kept.add(new Object[] {binding, null});
      }
      binding = codingB;
    }
    if (eq(kind, "link")) {
      binding = new LinkedHashMap<>();
      kept = new ArrayList<>();
    }
    List<Map<String, Object>> cslices = new ArrayList<>();
    for (Map<String, Object> c : eq(kind, "link") ? List.<Map<String, Object>>of() : kidsOf(cc + ".coding")) {
      if (isSlice(id(c)) && !eq(c.get("max"), "0")) {
        cslices.add(c);
      }
    }
    List<Map<String, Object>> sorted = new ArrayList<>(cslices);
    sorted.sort((x, y) -> Boolean.compare(num(x, "min", 0) < 1, num(y, "min", 0) < 1));
    // an optional coding slice's binding binds that coding only; a mandatory one's, or any next to an example binding, the concept
    Object sliceOn = null;
    List<Object[]> sliceParts = kept;
    boolean replaced = false;
    for (Map<String, Object> c : sorted) {
      Map<String, Object> cb = M(or(c.get("binding"), get(byIdOr(id(c) + ".code"), "binding")));
      if (!T(cb) || !T(cb.get("valueSet"))) {
        continue;
      }
      boolean mandatory = min1(c);
      if (!replaced && (eq(get(binding, "strength", "example"), "example") || mandatory && strictness(cb) <= strictness(binding))) {
        binding = cb;
        sliceOn = mandatory ? null : label(c);
        replaced = true;
      } else if (!split(str(cb.get("valueSet")), "|").get(0).equals(split(str(get(binding, "valueSet", "")), "|").get(0))) {
        sliceParts.add(new Object[] {cb, label(c)});
      }
    }
    List<Object> targets = new ArrayList<>();
    for (Map<String, Object> t : maps(e, "type")) {
      if (types.contains(t.get("code"))) {
        targets.addAll(list(t, "targetProfile"));
      }
    }
    if (eq(kind, "coded")) {
      targets = new ArrayList<>();
    } else if (eq(kind, "link")) {
      // the targets the profile narrows the reference part to
      List<Object> narrowed = new ArrayList<>();
      for (Object t : list(byIdOr(eid + ".reference"), "type")) {
        narrowed.addAll(list(t, "targetProfile"));
      }
      if (!narrowed.isEmpty()) {
        targets = narrowed;
      }
    }
    String vid = eid;
    if (types.equals(List.of("Extension"))) {
      Object[] info = extensionInfo(e);
      types = (List<String>) info[0];
      // a binding on the extension element itself narrows its value
      binding = T(binding.get("valueSet")) ? binding : (Map<String, Object>) info[1];
      targets = (List<Object>) info[2];
      vid = byId.containsKey(eid + ".value[x]") ? eid + ".value[x]" : eid;
      sliceParts = new ArrayList<>();
      sliceOn = null;
      if (T(binding.get("codingSlices"))) {
        // one line per coding slice, its codes for that coding only unless it must be given
        List<Object[]> cs = (List<Object[]>) binding.get("codingSlices");
        Map<String, Object> c0 = M(cs.get(0)[0]);
        Map<String, Object> b0 = M(cs.get(0)[1]);
        binding = b0;
        sliceOn = min1(c0) ? null : label(c0);
        for (Object[] cb : cs.subList(1, cs.size())) {
          if (!split(str(get(cb[1], "valueSet")), "|").get(0).equals(split(str(b0.get("valueSet")), "|").get(0))) {
            sliceParts.add(new Object[] {cb[1], label(M(cb[0]))});
          }
        }
      }
    }
    if (types.equals(List.of("Reference"))) {
      // a choice's binding is inherited by its Reference type slice, which it cannot bind
      binding = new LinkedHashMap<>();
    }
    boolean heldResource = resourceTypes(types);
    if (heldResource) {
      targets = new ArrayList<>();
      for (Map<String, Object> t : maps(e, "type")) {
        if (types.contains(t.get("code"))) {
          List<Object> ps = list(t, "profile");
          targets.addAll(!ps.isEmpty() ? ps : List.of("Resource", "DomainResource").contains(t.get("code")) ? List.of()
            : listOf("http://hl7.org/fhir/StructureDefinition/" + str(t.get("code"))));
        }
      }
    }
    List<Object[]> onPart = null;
    if (!types.equals(List.of("Extension")) && !T(binding.get("valueSet")) && types.size() == 1 && isUpper(head(types.get(0), 1))
      && !List.of("Reference", "CodeableConcept").contains(types.get(0)) && !heldResource) {
      onPart = partBinding(eid, types.get(0));
    }
    String code = !types.isEmpty() ? types.get(0) : "string";
    // the one type the profile marks Must Support is the one to show
    List<String> ms = new ArrayList<>();
    for (Map<String, Object> t : maps(e, "type")) {
      if (types.contains(t.get("code"))) {
        for (Object x : list(t, "extension")) {
          if (eq(get(x, "url"), "http://hl7.org/fhir/StructureDefinition/elementdefinition-type-must-support") && T(get(x, "valueBoolean"))) {
            ms.add(str(t.get("code")));
            break;
          }
        }
      }
    }
    String msCode = types.size() > 1 && ms.size() == 1 ? ms.get(0) : null;
    if (types.size() > 1) {
      Set<String> kinds = new HashSet<>();
      for (String t : types) {
        kinds.add(TYPE_MAP.getOrDefault(t, "text"));
      }
      String et = exampleType(eid);
      code = T(msCode) ? msCode : T(et) ? et : kinds.size() == 1 ? code : null;
    }
    if (types.contains(binding.get("forType")) && !T(exampleType(eid)) && !T(msCode)) {
      code = (String) binding.get("forType");
    }
    if (T(binding.get("forType")) && T(code) && !code.equals(binding.get("forType"))) {
      binding = new LinkedHashMap<>();
    }
    // a choice of a quantity and types that need other fields, whose units value set binds the quantity
    boolean mixed = types.size() > 1 && !T(msCode) && types.stream().anyMatch(t -> "quantity".equals(TYPE_MAP.get(t)) && !t.equals("Money"));
    if ((types.contains("Quantity") || str(get(e, "path", "")).endsWith("[x]")) && b.unitsOnly(binding)) {
      // a units value set binds the Quantity choice only, not the other types or their type slices
      code = T(code) ? code : types.contains("Quantity") ? "Quantity" : null;
      if ((!"quantity".equals(TYPE_MAP.get(code)) || "Money".equals(code)) && !mixed) {
        binding = new LinkedHashMap<>();
      }
    }
    if (types.size() > 1 || (!types.isEmpty() && eid.endsWith("[x]"))) {
      // a choice whose binding sits on its (possibly hidden) type slice, the one of the type shown
      List<Map<String, Object>> typed = new ArrayList<>();
      for (Map<String, Object> x : els) {
        if (id(x).startsWith(eid + ":") && !id(x).substring(eid.length()).contains(".") && !eq(x.get("max"), "0")
          && T(get(or(x.get("binding"), new LinkedHashMap<>()), "valueSet")) && list(x, "type").size() == 1
          && types.contains(get(list(x, "type").get(0), "code")) && bindable(List.of(str(get(list(x, "type").get(0), "code"))))
          && !(!"quantity".equals(TYPE_MAP.get(get(list(x, "type").get(0), "code"))) && b.unitsOnly(x.get("binding")))) {
          typed.add(x);
        }
      }
      if (!T(code) && !T(binding.get("valueSet"))) {
        code = !typed.isEmpty() ? (String) get(list(typed.get(0), "type").get(0), "code") : null;
      }
      for (Map<String, Object> x : typed) {
        if (eq(get(list(x, "type").get(0), "code"), code)) {
          binding = M(or(typeBinding(with(e, "binding", binding), x), new LinkedHashMap<>()));
          break;
        }
      }
    }
    if (T(msCode) && !("coded".equals(TYPE_MAP.get(msCode)) || "quantity".equals(TYPE_MAP.get(msCode)) && b.unitsOnly(binding))) {
      binding = new LinkedHashMap<>();
    }
    if (!T(code)) {
      List<String> coded = new ArrayList<>();
      if (T(binding.get("valueSet"))) {
        for (String t : types) {
          if ("coded".equals(TYPE_MAP.get(t))) {
            coded.add(t);
          }
        }
      }
      if (types.size() > 10 && coded.isEmpty()) {
        coded = List.of("string");
      }
      code = !coded.isEmpty() ? coded.get(0) : null;
      if (!T(code)) {
        code = types.get(0);
        for (String t : types) {
          if (!List.of("text", "coded").contains(TYPE_MAP.getOrDefault(t, "text"))) {
            code = t;
            break;
          }
        }
      }
    }
    String typ = heldResource || code.equals("canonical") && !targets.isEmpty() ? "link" : TYPE_MAP.getOrDefault(code, "text");
    if (code.equals("CodeableReference")) {
      typ = T(kind) ? kind : T(binding.get("valueSet")) ? "coded" : "link";
    }
    if (code.equals("Timing") && T(binding.get("valueSet"))) {
      // a Timing is not bindable: its binding is on its code, the common schedules
      sliceOn = "code";
    }
    // a choice of types that need different fields is entered as text, not in a field that fits one of them
    boolean choice = types.size() > 1 && !heldResource && !T(msCode);
    if (choice) {
      String ck = choiceKind(types, binding.get("valueSet"));
      typ = T(ck) ? ck : "text";
      if (!typ.equals("quantity") && b.unitsOnly(binding) && !mixed) {
        binding = new LinkedHashMap<>();
      }
    }
    boolean conditional = false;
    if (!T(binding.get("valueSet"))) {
      for (Map<String, Object> a : additionalBindings(binding)) {
        if (T(a.get("valueSet"))) {
          conditional = true;
        }
      }
    }
    List<String> sliceSystems = new ArrayList<>();
    List<String> openSystems = new ArrayList<>();
    if (Py.head(types, 1).equals(List.of("CodeableConcept"))) {
      List<Map<String, Object>> cs = cslices;
      if (!vid.equals(eid)) {
        cs = new ArrayList<>();
        for (Map<String, Object> c : kidsOf(vid + ".coding")) {
          if (isSlice(id(c)) && !eq(c.get("max"), "0")) {
            cs.add(c);
          }
        }
      }
      for (Map<String, Object> c : cs) {
        Object cf = fixedValue(c);
        Object sy = cf instanceof Map ? get(cf, "system") : fixedValue(byId.get(id(c) + ".system"));
        Object bound = get(or(c.get("binding"), get(byIdOr(id(c) + ".code"), "binding"), new LinkedHashMap<>()), "valueSet");
        if (sy instanceof String && !sliceSystems.contains(sy) && !T(bound)) {
          sliceSystems.add((String) sy);
          if (!((cf instanceof Map ? get(cf, "code") : fixedValue(byId.get(id(c) + ".code"))) instanceof String)) {
            openSystems.add((String) sy);
          }
        }
      }
    }
    List<String> parts = new ArrayList<>();
    if (types.equals(List.of("Coding"))) {
      parts.add("system");
    }
    parts.add("coding.system");
    parts.add("concept.coding.system");
    // a system fixed on the part itself narrows the value set; one in a pattern comes with its code
    Object pinned = null;
    for (String k : parts) {
      for (Frame f : frames(eid)) {
        Object v = fixedValue(f.els().get(f.base() + "." + k));
        if (pinned == null && v instanceof String) {
          pinned = v;
        }
      }
    }
    Object loose = pinned;
    if (!T(loose)) {
      for (String k : parts) {
        Object v = fixedPart(eid, k);
        if (v instanceof String) {
          loose = v;
          break;
        }
      }
    }
    Object own = fixedValue(e);
    // a code system pinned without a code: on the part itself, or as a pattern with only a system
    Object bare = pinned;
    if (!T(bare) && own instanceof Map && List.of(List.of("CodeableConcept"), List.of("Coding")).contains(Py.head(types, 1))) {
      for (Object c : asListOf(get(own, "coding", listOf(own)))) {
        if (c instanceof Map && get(c, "system") instanceof String && !has(c, "code")) {
          bare = get(c, "system");
          break;
        }
      }
    }
    if (T(bare) && T(binding.get("valueSet")) && in(binding.get("strength"), List.of("extensible", "preferred", "example"))) {
      List<Object> vsSystems = b.vsSystems(split(str(binding.get("valueSet")), "|").get(0));
      if (!vsSystems.isEmpty() && !vsSystems.contains(bare)) {
        // a suggested value set of another code system than the one the profile pins says nothing
        binding = new LinkedHashMap<>();
      }
    } else if (!sliceSystems.isEmpty() && T(binding.get("valueSet")) && eq(binding.get("strength"), "example")) {
      List<Object> vsSystems = b.vsSystems(split(str(binding.get("valueSet")), "|").get(0));
      if (!vsSystems.isEmpty() && vsSystems.stream().noneMatch(sliceSystems::contains)) {
        // codings the profile slices by other code systems than an example value set's
        binding = new LinkedHashMap<>();
      }
    }
    // a concept with neither codes nor a value set to choose from: its text is its value
    boolean freeConcept = false;
    if ((typ.equals("text") || typ.equals("coded")) && !choice) {
      Object fw = fixedPart(eid);
      boolean codedFixed = !sliceSystems.isEmpty() || conditional || T(loose)
        || (types.equals(List.of("Coding")) && fixedPart(eid, "code") instanceof String)
        || (fw instanceof Map && hasCode(fw)) || !childFixed(vid, false).isEmpty();
      freeConcept = code.equals("CodeableConcept") && !(T(binding.get("valueSet")) || codedFixed);
      // a binding on a structured type such as Timing binds its code part, not the field; a concept or coding without one is still a code
      // free text such as a string is chosen from a list unless the binding is only an example the profile inherits
      boolean firm = !eq(get(binding, "strength", "example"), "example") || diffBound.contains(eid) || isSlice(eid) && diffBound.contains(parentId(eid));
      typ = T(binding.get("valueSet")) && ("coded".equals(TYPE_MAP.get(code)) || PRIMITIVES.contains(code) && firm || code.equals("CodeableReference")) || codedFixed
        || code.equals("CodeableConcept") || code.equals("Coding") ? "coded" : "text";
    }
    Object cfgType = get(mapOr(cfg.get("types")), eid);
    if (TYPE_MAP.containsValue(cfgType)) {
      typ = (String) cfgType;
    }
    Map<String, Object> n = base(e, typ);
    if (typ.equals("coded") && "code".equals(code)) {
      n.put("option", true);
    }
    if (types.size() > 1 && !(heldResource && !targets.isEmpty())) {
      n.put("typeText", typeText(types));
    } else if (typ.equals("text") && List.of("Timing", "Attachment", "Signature", "Expression").contains(code) || code.equals("CodeableReference") && !T(kind)
      || code.equals("Money")) {
      n.put("typeText", typeText(List.of(code)));
    } else if (!namedProfiles(e).isEmpty()) {
      List<String> names = new ArrayList<>();
      for (String p : namedProfiles(e)) {
        names.add(b.titleFor(p));
      }
      n.put("typeText", String.join(" or ", dedupe(names)));
    }
    List<String> targetNames = new ArrayList<>();
    for (Object t : targets) {
      // a profile the packages don't have is named by its id, in words
      String name = ANY_RESOURCE.contains(split(str(t), "|").get(0)) ? null : T(b.sdByUrl(str(t))) ? b.titleFor(str(t)) : humanize(b.titleFor(str(t)));
      if (T(name) && !targetNames.contains(name)) {
        targetNames.add(name);
      }
    }
    if (!targetNames.isEmpty() || typ.equals("link") || !targets.isEmpty()) {
      boolean any = targetNames.isEmpty();
      for (Object t : targets) {
        any |= ANY_RESOURCE.contains(split(str(t), "|").get(0));
      }
      List<String> ts = new ArrayList<>(targetNames);
      if (any) {
        ts.add("Any resource");
      }
      n.put("target", b.targetText(ts));
    }
    Object on = T(binding.get("valueSet")) ? sliceOn : null;
    if (!T(on) && (typ.equals("quantity") || mixed) && b.unitsOnly(binding)) {
      // units are the quantity's, not values of their own
      on = "Unit";
    }
    List<Object[]> extraParts = new ArrayList<>();
    if (!T(binding.get("valueSet")) && !conditional && T(onPart)) {
      binding = M(onPart.get(0)[0]);
      on = onPart.get(0)[1];
      extraParts = new ArrayList<>(onPart.subList(1, onPart.size()));
    }
    if (T(binding.get("valueSet"))) {
      extraParts.addAll(sliceParts);
      if (types.equals(List.of("Coding"))) {
        // a coding's other bound parts, such as the code system version
        for (Object[] bo : partBinding(eid, "Coding")) {
          if (!eq(bo[1], "code")) {
            extraParts.add(bo);
          }
        }
      }
    }
    if (T(bare) && !n.containsKey("system")) {
      n.put("system", bare);
    }
    Map<String, Object> held = eid.contains(".coding:")
      ? (Map<String, Object>) or(get(or(byId.get(rpartition(eid, ".coding:")[0]), new LinkedHashMap<>()), "binding"), new LinkedHashMap<>())
      : new LinkedHashMap<>();
    if (!T(binding.get("valueSet")) && T(pinned) && T(held.get("valueSet")) && b.vsSystems(split(str(held.get("valueSet")), "|").get(0)).contains(pinned)) {
      binding = held;
    }
    Map<Object, Object> codes = T(binding.get("valueSet")) ? addBinding(n, binding, on, pinned) : new LinkedHashMap<>();
    if (eq(on, "Unit") && !typ.equals("quantity")) {
      // a text field for a choice offers no units to pick, it only names them
      n.remove("options");
      n.remove("more");
    }
    String shortS = str(get(e, "short", ""));
    List<String> picked = new ArrayList<>();
    if (CODE_LIST.matcher(shortS).lookingAt() && !rstrip(shortS, " .").endsWith("+")) {
      for (String c : re("[|\uff5c]").split(rstrip(shortS, " ."), -1)) {
        picked.add(strip(c));
      }
    }
    if (typ.equals("coded") && !picked.isEmpty() && eq(binding.get("strength"), "required") && !T(on) && codes.keySet().containsAll(picked)
      && !new HashSet<Object>(picked).equals(codes.keySet())) {
      Map<String, Object> core = or(b.sdByUrl("http://hl7.org/fhir/StructureDefinition/" + str(get(sd, "type", ""))), new LinkedHashMap<>());
      Object coreShort = null;
      for (Object x : list(get(core, "snapshot", new LinkedHashMap<>()), "element")) {
        if (eq(get(x, "path"), e.get("path"))) {
          coreShort = get(x, "short");
          break;
        }
      }
      if (!eq(e.get("short"), coreShort)) {
        // a short the profile rewrote to list fewer of the value set's codes, as an invariant may enforce
        List<Object> names = new ArrayList<>();
        for (Map.Entry<Object, Object> en : codes.entrySet()) {
          if (picked.contains(en.getKey())) {
            names.add(T(en.getValue()) ? en.getValue() : en.getKey());
          }
        }
        if (names.size() <= MAX_VALUES) {
          Map<String, Object> scores = M(or(n.get("scores"), new LinkedHashMap<>()));
          List<Object> vals = new ArrayList<>();
          for (Object x : names) {
            vals.add(scores.containsKey(x) ? str(x) + " (" + fmtG(scores.get(x)) + ")" : x);
          }
          n.put("values", vals);
        }
        n.put("options", names);
        n.remove("more");
      }
    }
    if (typ.equals("coded") && !T(binding.get("valueSet")) && !conditional && T(loose)) {
      Map<Object, Object> ownCodes = b.systemCodes(loose);
      n.put("values", T(ownCodes) && ownCodes.size() <= MAX_VALUES ? new ArrayList<Object>(ownCodes.values()) : listOf(anyCode(b.systemTitle(loose))));
      if (T(ownCodes)) {
        n.put("options", new ArrayList<Object>(Py.head(new ArrayList<Object>(ownCodes.values()), MAX_OPTIONS)));
        if (ownCodes.size() > MAX_OPTIONS) {
          n.put("more", (long) (ownCodes.size() - MAX_OPTIONS));
        }
      }
    } else if (typ.equals("coded") && !T(binding.get("valueSet")) && !conditional && !sliceSystems.isEmpty()) {
      List<Object> vals = new ArrayList<>();
      for (String sy : sliceSystems) {
        vals.add(anyCode(b.systemTitle(sy)));
      }
      n.put("values", vals);
    } else if (typ.equals("coded") && T(binding.get("valueSet"))) {
      // codings of other systems the profile pins beside the value set
      List<Object> vsSystems = b.vsSystems(split(str(binding.get("valueSet")), "|").get(0));
      List<Object> others = new ArrayList<>();
      if (T(bare) && !vsSystems.isEmpty()) {
        others.add(bare);
      }
      others.addAll(openSystems);
      List<Object> vals = new ArrayList<>(list(n, "values"));
      for (Object sy : dedupe(others)) {
        if (!vsSystems.contains(sy) || eq(binding.get("strength"), "example")) {
          vals.add(anyCode(b.systemTitle(sy)));
        }
      }
      n.put("values", vals);
    }
    if (conditional) {
      List<Map<String, Object>> also = new ArrayList<>();
      for (Map<String, Object> a : additionalBindings(binding)) {
        if (T(a.get("valueSet"))) {
          also.add(additionalBinding(a));
        }
      }
      Map<String, Object> vs = new LinkedHashMap<>(also.get(0));
      vs.put("total", "");
      if (also.size() > 1) {
        vs.put("also", new ArrayList<Object>(also.subList(1, also.size())));
      }
      n.put("vs", vs);
      List<Object> vals = new ArrayList<>();
      for (Map<String, Object> a : also) {
        vals.add(T(a.get("when")) ? "When " + str(a.get("when")) + ": " + str(a.get("title")) : a.get("title"));
      }
      n.put("values", vals);
    }
    for (Object[] bo : extraParts) {
      Map<String, Object> t = new LinkedHashMap<>();
      Map<Object, Object> merged = new LinkedHashMap<>(addBinding(t, M(bo[0]), bo[1], null));
      merged.putAll(codes);
      codes = merged;
      if (eq(get(t.get("vs"), "url"), get(n.get("vs"), "url"))) {
        continue; // a slice or part bound to the value set the field shows already
      }
      List<Object> vals = new ArrayList<>(list(n, "values"));
      vals.addAll(list(t, "values"));
      n.put("values", vals);
      Map<String, Object> tv = M(t.get("vs"));
      Map<String, Object> also = new LinkedHashMap<>();
      for (String k : List.of("title", "strength", "page", "href", "on")) {
        if (tv.containsKey(k)) {
          also.put(k, tv.get(k));
        }
      }
      ((List<Object>) M(n.get("vs")).computeIfAbsent("also", z -> new ArrayList<>())).add(also);
    }
    List<Object> systems = T(binding.get("valueSet")) ? b.vsSystems(split(str(binding.get("valueSet")), "|").get(0)) : new ArrayList<>();
    Map<String, Object> exOpts = new LinkedHashMap<>();
    List<String> exs = exampleValues(eid, codes, systems, false, exOpts);
    if (!exs.isEmpty()) {
      n.put("ex", listing(exs));
    }
    if (exs.size() > 1) {
      n.put("exs", Py.head(exs, MAX_VALUES));
    }
    if (!exs.isEmpty() && partition(eid, ".")[2].contains(".")) {
      List<String> fx = Py.head(exampleValues(eid, codes, systems, true, exOpts), MAX_VALUES);
      if (!fx.equals(Py.head(exs, MAX_VALUES))) {
        n.put("fx", fx);
      }
    }
    if (!exOpts.isEmpty()) {
      // the listed option each coded example stands for, where the form names it otherwise
      n.put("exOpts", exOpts);
    }
    List<Map<String, Object>> suggested = typ.equals("coded") && code.equals("CodeableConcept") && T(binding.get("valueSet")) ? childFixed(eid, true) : new ArrayList<>();
    if (!suggested.isEmpty() && childFixed(eid, false).isEmpty()) {
      for (Map<String, Object> c : suggested) {
        Object d = dispOr(c.get("display"), c.get("system"), c.get("code"));
        c.put("display", T(d) ? d : or(sliceShort(eid, c.get("code")), c.get("code")));
        codes.putIfAbsent(c.get("code"), c.get("display"));
      }
      List<Object> names = new ArrayList<>();
      for (Map<String, Object> c : suggested) {
        if (!names.contains(c.get("display"))) {
          names.add(c.get("display"));
        }
      }
      List<Object> vals = new ArrayList<>(names);
      for (Object x : list(n, "values")) {
        if (!in(x, names)) {
          vals.add(x);
        }
      }
      n.put("values", vals);
      List<Object> opts = new ArrayList<>(names);
      for (Object x : list(n, "options")) {
        if (!in(x, names)) {
          opts.add(x);
        }
      }
      n.put("options", opts);
    }
    Object[] fixed = firstFixed(e);
    if (fixed == null) {
      // an extension's value, the choice element of a type slice, the datatype profile
      for (Frame f : frames(eid)) {
        if (fixed == null) {
          fixed = firstFixed(f.els().get(f.base()));
        }
      }
    }
    boolean ownSet = false;
    if (inherited(eid) != null && (fixed == null || eq(fixed[1], inherited(eid)) && !diffFixed.contains(eid))) {
      fixed = fixed != null ? fixed : new Object[] {"pattern", inherited(eid)};
      // a pattern the enclosing element sets leaves room for more codings, such as one from a value set the slice binds itself
      Object up = or(get(byIdOr(parentId(eid)), "binding"), EMPTY);
      String mineVs = split(str(get(binding, "valueSet", "")), "|").get(0);
      ownSet = isSlice(eid) && !mineVs.isEmpty() && !mineVs.equals(split(str(get(up, "valueSet", "")), "|").get(0));
    }
    Object whole = fixed != null ? fixed[1] : null;
    if (fixed != null && fixed[1] instanceof Map && !hasCode(fixed[1])
      && !(get(fixed[1], "text") instanceof String && !T(get(fixed[1], "coding")))
      && !isNum(get(fixed[1], "value")) && !(get(fixed[1], "unit") instanceof String)) {
      fixed = null;
    }
    if (fixed == null && code.equals("CodeableReference") && fixedValue(byId.get(eid + ".concept")) instanceof Map) {
      fixed = new Object[] {"pattern", fixedValue(byId.get(eid + ".concept"))};
    }
    String conceptPath = vid + (code.equals("CodeableReference") ? ".concept" : "");
    if (fixed == null && typ.equals("coded") && !childFixed(conceptPath, false).isEmpty()) {
      fixed = new Object[] {"pattern", dict("coding", new ArrayList<Object>(childFixed(conceptPath, false)))};
    }
    if (fixed == null && types.equals(List.of("Coding")) && fixedPart(eid, "code") instanceof String) {
      Map<String, Object> pat = new LinkedHashMap<>();
      for (String k : List.of("system", "code", "display")) {
        Object v = fixedPart(eid, k);
        if (v instanceof String) {
          pat.put(k, v);
        }
      }
      fixed = new Object[] {"pattern", pat};
    }
    if (types.equals(List.of("Coding")) && fixed != null && fixed[1] instanceof Map && has(fixed[1], "code") && !T(get(fixed[1], "display"))
      && fixedPart(eid, "display") instanceof String) {
      fixed = new Object[] {fixed[0], with(M(fixed[1]), "display", fixedPart(eid, "display"))};
    }
    if (fixed == null && typ.equals("quantity") && isNum(fixedPart(eid, "value"))) {
      Map<String, Object> pat = new LinkedHashMap<>();
      for (String k : List.of("comparator", "value", "unit", "code", "system", "currency")) {
        Object v = fixedPart(eid, k);
        if (v != null) {
          pat.put(k, v);
        }
      }
      fixed = new Object[] {"pattern", pat};
    }
    List<String> main = new ArrayList<>(VALUE_PARTS.getOrDefault(code, List.of()));
    if (freeConcept) {
      main.add("text");
    }
    if (fixed == null) {
      for (String rel : main) {
        Object v = fixedPart(eid, rel);
        if (v instanceof String) {
          fixed = T(v) ? new Object[] {"fixed", v} : null;
          break;
        }
      }
    }
    Object unit = or(fixedPart(eid, "unit"), fixedPart(eid, "code"));
    if (fixed != null && typ.equals("quantity") && fixed[1] instanceof Map && !has(fixed[1], "value")) {
      unit = unit instanceof String ? unit : or(get(fixed[1], "unit"), get(fixed[1], "code"));
      fixed = null;
    }
    if (fixed == null && typ.equals("quantity") && unit instanceof String && T(unitText((String) unit))) {
      n.put("values", listOf("Unit: " + unitText((String) unit)));
      n.put("options", listOf(unitText((String) unit)));
      n.remove("more");
      // a units value set offers a choice that a fixed unit leaves no room for
      n.remove("vs");
    }
    if (fixed != null) {
      Object fv = fixed[1];
      List<Object> codings = fv instanceof Map ? list(fv, "coding") : new ArrayList<>();
      if (fv instanceof Map && has(fv, "code") && has(fv, "system")) {
        codings = listOf(fv);
      }
      for (Object c : codings) {
        Object disp = has(c, "code") ? or(dispOr(get(c, "display"), get(c, "system"), get(c, "code")), sliceShort(vid, get(c, "code"))) : false;
        if (T(disp)) {
          codes.put(get(c, "code"), disp);
        }
      }
      String shown;
      if (codings.size() > 1) {
        List<String> ss = new ArrayList<>();
        for (Object c : codings) {
          ss.add(fmt(c, codes));
        }
        shown = String.join(", ", ss);
      } else {
        shown = fmt(fv, codes);
      }
      if (fv instanceof String && List.of("canonical", "uri", "url").contains(code) && !rpartition(eid, ".")[2].equals("url")) {
        // a canonical names what it points to, as the example beside it does
        String u = (String) fv;
        Path found = b.packages().get(u);
        if (found == null) {
          found = b.packages().get(split(u, "|").get(0));
        }
        Map<String, Object> res = found != null && !T(b.sdByUrl(u)) ? M(b.load(found)) : new LinkedHashMap<>();
        Object named = or(res.get("title"), res.get("name"));
        shown = T(b.sdByUrl(u)) ? b.titleFor(u) : T(b.canonical(u)) ? b.describe(b.canonical(u), null) : named instanceof String ? (String) named : shown;
      }
      Object ref = fv instanceof String ? fv : fv instanceof Map && M(fv).size() == 1 ? get(fv, "reference") : null;
      if (code.equals("Reference") && ref instanceof String && b.findInstance((String) ref, example) != null) {
        // a fixed link names the guide's record it points to
        String d = b.describe((String) ref, example);
        shown = T(d) ? d : shown;
      }
      if (!codings.isEmpty() && eq(n.get("type"), "coded")) {
        // every repetition carries the fixed code, so one that reads the same is said once
        String ex = listing(dedupe(exampleValues(eid, codes, systems, false)));
        ex = T(ex) ? ex : null;
        // the example's own name for the code, commas and all; repetitions are set apart by SEP
        if (T(ex) && !ex.contains(SEP) && eq(shown, get(codings.get(0), "code"))) {
          shown = ex;
        }
        List<String> lines = new ArrayList<>(List.of(shown));
        if (codings.size() > 1) {
          // the codes the concept must carry together, those with a display first, each meaning said once
          lines = new ArrayList<>();
          List<String> tagged = new ArrayList<>();
          // each named by its code system, when they come from several
          Set<Object> systemsOf = new HashSet<>();
          for (Object c : codings) {
            systemsOf.add(get(c, "system"));
          }
          boolean several = systemsOf.size() > 1;
          Set<String> seenKeys = new HashSet<>();
          List<Object> order = new ArrayList<>(codings);
          final Map<Object, Object> cd = codes;
          order.sort((x, y) -> Boolean.compare(!T(cd.get(get(x, "code"))), !T(cd.get(get(y, "code")))));
          for (Object c : order) {
            String sy = get(c, "system") instanceof String ? (String) get(c, "system") : "";
            String name = T(sy) ? str(or(SYSTEM_NAMES.get(sy), b.systemTitle(sy))) : "";
            name = match("(https?|urn):", name) != null ? "" : name;
            Object known = codes.get(get(c, "code"));
            String x = T(known) ? str(known) : T(name) ? name + " " + str(get(c, "code")) : fmt(c, codes);
            // a SNOMED CT display's semantic tag, as in "(observable entity)", does not make it another meaning
            String key = textKey(sy.equals("http://snomed.info/sct") ? sub(" \\([^()]*\\)$", "", x) : x);
            if (seenKeys.add(key)) {
              lines.add(x);
              tagged.add(several && T(name) && T(known) ? x + " (" + name + ")" : x);
            }
          }
          // one value, so that codes required together do not read as alternatives; an example of one of them says no more
          ex = ex != null && lines.contains(ex) ? String.join(" + ", tagged) : ex;
          lines = new ArrayList<>(List.of(String.join(" + ", tagged)));
          shown = lines.get(0);
        }
        List<Object> vals = new ArrayList<>();
        for (String x : lines) {
          vals.add("Fixed: " + x);
        }
        n.put("values", vals);
        n.put("options", listOf(shown));
        n.remove("more");
        n.remove("exs");
        n.remove("fx");
        n.remove("exOpts");
        if (T(ex)) {
          n.put("ex", ex);
        }
        if (T(ex) && !ex.equals(shown) && !ex.contains(",")) {
          Map<String, Object> eo = new LinkedHashMap<>();
          eo.put(ex, shown);
          n.put("exOpts", eo);
        }
      } else if ((fv instanceof String || (codings.isEmpty() && str(fixed[0]).startsWith("fixed"))) && eq(n.get("type"), "coded")) {
        n.put("values", listOf("Fixed: " + shown));
        n.put("options", listOf(shown));
        n.remove("more");
        n.remove("exs");
      } else {
        ((List<Object>) n.computeIfAbsent("values", z -> new ArrayList<>())).add(0, "Fixed: " + shown);
      }
      Object vsn = n.get("vs");
      if (eq(n.get("type"), "coded") && (!codings.isEmpty() || fv instanceof String || str(fixed[0]).startsWith("fixed")) && !ownSet) {
        // a value set offers a choice that a fixed code leaves no room for
        n.remove("vs");
      } else if (in(get(or(vsn, new LinkedHashMap<>()), "strength"), List.of("preferred", "example")) && !T(get(vsn, "also"))) {
        // a suggested value set says nothing once the code is fixed
        n.remove("vs");
      }
      // an example that carries the fixed code says nothing more, whatever its own wording; nor does the fixed canonical as written
      List<Map<String, Object>> heldC = new ArrayList<>();
      if (T(example) && !codings.isEmpty()) {
        for (Object v : resolve(listOf(example), pathSegs(eid), root(eid))) {
          heldC.add(conceptOf(v));
        }
      }
      boolean agrees = !heldC.isEmpty();
      for (Map<String, Object> x : heldC) {
        boolean hit = false;
        if (x != null) {
          for (Object c : list(x, "coding")) {
            if (c instanceof Map) {
              for (Object f : codings) {
                if (eq(get(c, "code"), get(f, "code")) && eq(M(c).containsKey("system") ? get(c, "system") : get(f, "system"), get(f, "system"))) {
                  hit = true;
                }
              }
            }
          }
        }
        if (!hit) {
          agrees = false;
          break;
        }
      }
      Set<Object> fixedSaid = new HashSet<>(Arrays.asList(shown, fv instanceof String ? fv : shown));
      boolean exSaid = T(n.get("ex")) && fixedSaid.containsAll(!exs.isEmpty() ? exs : List.of(n.get("ex")));
      if (eq(n.get("ex"), shown) || exSaid || T(n.get("ex")) && agrees) {
        for (String k : List.of("ex", "exs", "fx", "exOpts")) {
          n.remove(k);
        }
        // the example carries the fixed value: the form fills it in
        n.put("exfix", true);
      }
      List<Object> said = new ArrayList<>(Arrays.asList(shown, fv instanceof String ? fv : null));
      for (Object c : codings) {
        said.add(get(c, "code"));
        said.add(get(c, "display"));
      }
      for (Object c : codings) {
        said.add(codes.get(get(c, "code")));
      }
      Set<String> saidKeys = new HashSet<>();
      for (Object x : said) {
        if (x instanceof String) {
          saidKeys.add(textKey(x));
        }
      }
      if (!descs.containsKey(eid) && saidKeys.contains(textKey(n.get("desc")))) {
        // a description that only names the fixed value
        n.put("desc", description(e, n.get("label"), said));
      }
    }
    List<Map<String, Object>> src = new ArrayList<>();
    src.add(e);
    if (typ.equals("quantity") && byId.containsKey(eid + ".value")) {
      src.add(byId.get(eid + ".value"));
    }
    if (typeCodes(e).equals(List.of("Extension"))) {
      if (byId.containsKey(eid + ".value[x]")) {
        src.add(byId.get(eid + ".value[x]"));
        for (Map<String, Object> x : kidsOf(eid + ".value[x]")) {
          if (isSlice(id(x))) {
            src.add(x);
          }
        }
      } else {
        List<Map<String, Object>> xels = elements(or(extSd(e), new LinkedHashMap<>()), "snapshot");
        Object raw = get(get(or(extSd(e), new LinkedHashMap<>()), "snapshot", new LinkedHashMap<>()), "element");
        if (!T(raw)) {
          xels = List.of(dict("id", ""));
        }
        vid = str(xels.get(0).get("id")) + ".value[x]";
        for (Map<String, Object> x : xels) {
          String xid = str(x.get("id"));
          if (xid.equals(vid) || (xid.startsWith(vid + ":") && !xid.substring(vid.length()).contains("."))) {
            src.add(x);
          }
        }
      }
    }
    List<Object> lo = new ArrayList<>();
    List<Object> hi = new ArrayList<>();
    for (Map<String, Object> x : src) {
      for (Map.Entry<String, Object> en : x.entrySet()) {
        if (en.getKey().startsWith("minValue") && lo.isEmpty()) {
          lo.add(en.getValue());
        }
        if (en.getKey().startsWith("maxValue") && hi.isEmpty()) {
          hi.add(en.getValue());
        }
      }
    }
    if (!lo.isEmpty() || !hi.isEmpty()) {
      String loS = !lo.isEmpty() ? fmt(lo.get(0)) : "";
      String hiS = !hi.isEmpty() ? fmt(hi.get(0)) : "";
      ((List<Object>) n.computeIfAbsent("values", z -> new ArrayList<>())).add(!lo.isEmpty() && !hi.isEmpty() ? "Range: " + loS + " to " + hiS
        : !lo.isEmpty() ? "Minimum: " + loS : "Maximum: " + hiS);
      if (typ.equals("count") || typ.equals("decimal")) {
        n.put("range", listOf(!lo.isEmpty() && isNum(lo.get(0)) ? lo.get(0) : null, !hi.isEmpty() && isNum(hi.get(0)) ? hi.get(0) : null));
      }
    }
    if (FIXED_PARTS.containsKey(code)) {
      Set<String> done = new HashSet<>();
      for (String p : FIXED_PARTS.get(code)) {
        // a link's identifier type is its own part, named so as not to read as the resource type
        String key = p.equals("identifier.type") ? p.replace(".", "_") : split(p, ".").get(0);
        if (done.contains(key) || main.contains(key) || fixed != null && fixed[1] instanceof Map && M(fixed[1]).containsKey(key)) {
          continue;
        }
        Object fv = fixedPart(eid, p);
        if (fv == null && whole instanceof Map) {
          List<Object> dug = dig(whole, split(p, "."));
          fv = dug.isEmpty() ? null : dug.get(0);
        }
        if (fv == null && !childFixed(vid + "." + p, false).isEmpty()) {
          fv = dict("coding", new ArrayList<Object>(childFixed(vid + "." + p, false)));
        }
        if (fv == null) {
          fv = fixedTree(eid, p);
        }
        Object c = null;
        if (fv instanceof Map) {
          // a signature's type is a coding
          List<Object> cl = M(fv).containsKey("coding") ? list(fv, "coding") : code.equals("Signature") ? listOf(fv) : List.of();
          c = cl.isEmpty() ? null : cl.get(0);
        }
        Object shown;
        if (T(c)) {
          shown = dispOr(get(c, "display"), get(c, "system"), get(c, "code"), get(c, "code"));
        } else if (fv instanceof String) {
          String csys = CODE_SYSTEMS.get(code + "|" + p);
          shown = csys != null ? dispOr(null, csys, fv, humanize((String) fv)) : fv;
        } else if (fv instanceof Map || isNum(fv)) {
          shown = fmt(noSystem(fv));
        } else {
          shown = null;
        }
        if (T(shown) && p.equals(PART_BINDING.get(code)) && n.containsKey("vs")) {
          // the fixed part is the one the field's value set binds, e.g. Money.currency
          String title = str(get(n.get("vs"), "title"));
          List<Object> vals = new ArrayList<>();
          for (Object x : list(n, "values")) {
            if (!str(x).startsWith(title) && !in(split(str(x), " (").get(0), list(n, "options"))) {
              vals.add(x);
            }
          }
          n.put("values", vals);
          n.put("options", listOf(shown));
          n.remove("more");
          // and its value set no choice; the value sets of other parts stay
          List<Object> rest = list(n.remove("vs"), "also");
          if (!rest.isEmpty()) {
            Map<String, Object> nv = new LinkedHashMap<>(M(rest.get(0)));
            if (rest.size() > 1) {
              nv.put("also", new ArrayList<Object>(rest.subList(1, rest.size())));
            }
            n.put("vs", nv);
          }
        } else if (T(shown) && n.containsKey("vs")) {
          Map<String, Object> vs = M(n.get("vs"));
          List<Map<String, Object>> all = new ArrayList<>();
          all.add(vs);
          all.addAll(maps(vs, "also"));
          String hk = humanize(key);
          boolean hit = false;
          for (Map<String, Object> v : all) {
            hit |= eq(v.get("on"), hk);
          }
          if (hit) {
            // the value set of a part the profile fixes, e.g. an identifier's type, offers no choice
            List<Map<String, Object>> rest = new ArrayList<>();
            for (Map<String, Object> v : all) {
              if (!eq(v.get("on"), hk)) {
                rest.add(v);
              }
            }
            if (eq(vs.get("on"), hk)) {
              n.remove("options");
              n.remove("more");
            }
            n.remove("vs");
            if (!rest.isEmpty()) {
              Map<String, Object> nv = new LinkedHashMap<>();
              for (Map.Entry<String, Object> en : rest.get(0).entrySet()) {
                if (!en.getKey().equals("also")) {
                  nv.put(en.getKey(), en.getValue());
                }
              }
              if (rest.size() > 1) {
                nv.put("also", new ArrayList<Object>(rest.subList(1, rest.size())));
              }
              n.put("vs", nv);
            }
          }
        }
        if (T(shown) && key.equals("text") && list(n, "values").contains("Fixed: " + str(shown))) {
          // a fixed text that only repeats the fixed code's display
          done.add(key);
        } else if (T(shown)) {
          done.add(key);
          List<Object> vals = new ArrayList<>();
          for (Object x : list(n, "values")) {
            if (!str(x).startsWith(humanize(key) + ":")) {
              vals.add(x);
            }
          }
          vals.add(humanize(key) + ": " + str(shown));
          n.put("values", vals);
        }
      }
    }
    Map<String, Object> cfgValues = mapOr(cfg.get("values"));
    if (cfgValues.containsKey(eid)) {
      List<Object> vals = new ArrayList<>(asListOf(cfgValues.get(eid)));
      vals.addAll(list(n, "values"));
      n.put("values", vals);
    }
    if (n.containsKey("values") && !T(n.get("values"))) {
      n.remove("values");
    }
    return n;
  }

  /** Invariants the profile (or a profile it derives from) adds, as (element id, text) pairs. */
  List<String[]> rules() {
    Map<String, Object> core = or(b.sdByUrl("http://hl7.org/fhir/StructureDefinition/" + str(get(sd, "type", ""))), new LinkedHashMap<>());
    Set<Object> own = new HashSet<>();
    for (Map<String, Object> x : elements(core, "snapshot")) {
      for (Object c : list(x, "constraint")) {
        own.add(get(c, "key"));
      }
    }
    Set<K> restated = b.releaseKeys(str(get(sd, "type", "")));
    List<Object[]> out = new ArrayList<>();
    Set<K> seen = new HashSet<>();
    for (Map<String, Object> x : els) {
      String xid = id(x);
      List<String> parts = split(xid, ".");
      boolean skip = parts.size() > 1 && ROOT_TECH.contains(split(parts.get(1), ":").get(0));
      for (int i = 2; i <= parts.size() && !skip; i++) {
        String pre = String.join(".", parts.subList(0, i));
        for (String q : new String[] {pre, sub(":[^.]*$", "", pre)}) {
          if (prohibited(byIdOr(q))) {
            skip = true;
          }
        }
      }
      // a type slice of a choice that no longer allows its type, e.g. valueQuantity where value[x] is only integer
      for (int i = 0; i < parts.size() && !skip; i++) {
        String seg = parts.get(i);
        if (seg.contains("[x]:")) {
          Set<Object> codes = new HashSet<>(typeCodes(byIdOr(String.join(".", parts.subList(0, i + 1)))));
          List<String> up = new ArrayList<>(parts.subList(0, i));
          up.add(split(seg, ":").get(0));
          codes.retainAll(types(byIdOr(String.join(".", up))));
          skip = codes.isEmpty();
        }
      }
      if (skip) {
        continue;
      }
      List<Object> cons = new ArrayList<>(list(x, "constraint"));
      if (resourceTypes(types(x))) {
        // a resource held inline, as a Bundle entry's, keeps only the rules a profile of this one's type adds, not those of the resource's own profile
        List<Object> keep = new ArrayList<>();
        for (Object c : cons) {
          Map<String, Object> src = or(b.sdByUrl(split(str(or(get(c, "source"), "")), "|").get(0)), EMPTY);
          if (eq(src.get("type"), sd.get("type")) && eq(src.get("derivation"), "constraint")) {
            keep.add(c);
          }
        }
        cons = keep;
      }
      DatatypeRules dr = datatypeRules(x);
      if (typeCodes(x).equals(List.of("Extension")) && T(get(list(x, "type").get(0), "profile"))) {
        List<Map<String, Object>> xels = elements(or(extSd(x), new LinkedHashMap<>()), "snapshot");
        if (xels.isEmpty()) {
          xels = new ArrayList<>(List.of(dict("id", "")));
        }
        String x0 = id(xels.get(0));
        // a part the profile's snapshot also lists carries its own rules
        for (Map<String, Object> y : xels) {
          if (!eq(y.get("max"), "0") && (y == xels.get(0) || !byId.containsKey(xid + from(id(y), len(x0))))) {
            cons.addAll(list(y, "constraint"));
          }
        }
      }
      for (Object c : cons) {
        String src = split(str(or(get(c, "source"), "")), "|").get(0);
        Map<String, Object> base = !src.isEmpty() ? b.sdByUrl(src) : null;
        Object key = get(c, "key");
        String expr = String.join(" ", splitWs(str(or(get(c, "expression"), ""))));
        String bare = sub(":[^.]*", "", xid);
        boolean drop = own.contains(key) || in(key, List.of("ele-1", "ext-1")) || restated.contains(new K(key, expr, get(c, "severity")))
            || dr.urls().contains(src) || dr.keys().contains(key);
        if (!drop && !bare.equals(xid)) {
          for (Object k : list(byIdOr(bare), "constraint")) {
            if (eq(get(k, "key"), key)) {
              drop = true;
            }
          }
        }
        drop = drop || b.coreKeys().contains(new K(key, expr)) || seen.contains(new K(xid, key)) || !(get(c, "human") instanceof String);
        if (!drop && src.startsWith("http://hl7.org/fhir/StructureDefinition/") && !eq(get(or(base, new LinkedHashMap<>()), "kind"), "resource")) {
          if (!T(base)) {
            drop = true;
          } else {
            for (Map<String, Object> y : elements(base, "snapshot")) {
              for (Object k : list(y, "constraint")) {
                if (eq(get(k, "key"), key)) {
                  drop = true;
                }
              }
            }
          }
        }
        if (drop) {
          continue;
        }
        // a datatype profile's rule, e.g. a national Address profile's: kept unless it is about a part this field prohibits
        boolean typerule = list(x, "constraint").contains(c) && (dr.purls().contains(src) || dr.pkeys().contains(key)
            || in(get(base, "kind"), List.of("complex-type", "primitive-type")) && !eq(base.get("type"), "Extension"));
        if (typerule && inapplicable(x, c) || untyped(x, c)) {
          continue;
        }
        seen.add(new K(xid, key));
        String text = String.join(" ", splitWs(sub("`([^`]+)`", m -> m.group(1), (String) get(c, "human")))) + (eq(get(c, "severity"), "warning") ? " (recommended)" : "");
        K g = typerule && rpartition(xid, ".")[2].contains(":") ? new K(rpartition(xid, ":")[0], key) : null;
        out.add(new Object[] {xid, text, g});
      }
    }
    // the same datatype profile rule on several slices of a field is shown once, on the field
    Map<K, Integer> many = new HashMap<>();
    for (Object[] o : out) {
      if (o[2] != null) {
        many.merge(new K(o[2], o[1]), 1, Integer::sum);
      }
    }
    Set<K> done = new HashSet<>();
    List<String[]> rules = new ArrayList<>();
    for (Object[] o : out) {
      K g = (K) o[2];
      if (g != null && many.get(new K(g, o[1])) > 1) {
        if (done.add(new K(g, o[1]))) {
          rules.add(new String[] {str(g.a()), (String) o[1]});
        }
      } else {
        rules.add(new String[] {(String) o[0], (String) o[1]});
      }
    }
    return rules;
  }

  /** Whether a datatype profile's rule is about an extension or part the element prohibits, e.g. a house number rule on a post box address. */
  private static final Pattern TYPE_TEST = re("(?<![\\w.$])(\\w+)\\.(?:ofType|as)\\((\\w+)\\)((?:\\.\\w+(?:\\([^()]*\\))?)*)"
    + "|\\(\\s*(\\w+)\\s+as\\s+(\\w+)\\s*\\)((?:\\.\\w+(?:\\([^()]*\\))?)*)");

  /**
   * Whether a rule is only about a choice's value of types the choice no longer allows, e.g. a UCUM rule on value.ofType(Quantity)
   * where value[x] is only a CodeableConcept: every path in it is a type test, X.ofType(T), X.as(T) or (X as T), and no type the
   * choice allows is or derives from a tested one.
   */
  boolean untyped(Map<String, Object> e, Object c) {
    String expr = sub("'(?:[^'\\\\]|\\\\.)*'", "''", str(or(get(c, "expression"), "")));
    List<java.util.regex.MatchResult> tests = new ArrayList<>();
    Matcher m = TYPE_TEST.matcher(expr);
    while (m.find()) {
      tests.add(m.toMatchResult());
    }
    if (tests.isEmpty()) {
      return false;
    }
    Set<String> words = new HashSet<>(findall("[A-Za-z_$][\\w$]*", TYPE_TEST.matcher(expr).replaceAll(" ")));
    words.removeAll(Set.of("or", "and", "xor", "implies", "not", "true", "false"));
    if (!words.isEmpty()) {
      return false;
    }
    for (java.util.regex.MatchResult t : tests) {
      String name = t.group(1) != null ? t.group(1) : t.group(4);
      String typ = t.group(1) != null ? t.group(2) : t.group(5);
      Map<String, Object> choice = byId.get(id(e) + "." + name + "[x]");
      if (choice == null && rpartition(sub(":[^.]*$", "", id(e)), ".")[2].equals(name + "[x]")) {
        choice = e;
      }
      List<String> allowed = choice != null ? types(choice) : List.of();
      if (allowed.isEmpty()) {
        return false;
      }
      for (String ty : allowed) {
        String url = "http://hl7.org/fhir/StructureDefinition/" + ty;
        while (T(url)) {
          if (rpartition(url, "/")[2].equals(typ)) {
            return false;
          }
          url = split(str(or(get(b.sdByUrl(url), "baseDefinition"), "")), "|").get(0);
        }
      }
    }
    return true;
  }

  boolean inapplicable(Map<String, Object> e, Object c) {
    String expr = str(or(get(c, "expression"), ""));
    List<Map<String, Object>> under = new ArrayList<>();
    for (Map<String, Object> x : els) {
      if (id(x).startsWith(id(e) + ".")) {
        under.add(x);
      }
    }
    for (String url : findall("'(https?://[^']+)'", expr)) {
      List<Map<String, Object>> exts = new ArrayList<>();
      for (Map<String, Object> x : under) {
        boolean hit = false;
        for (Object t : list(x, "type")) {
          for (Object p : list(t, "profile")) {
            hit |= split(str(p), "|").get(0).equals(url);
          }
        }
        if (hit) {
          exts.add(x);
        }
      }
      if (!exts.isEmpty() && exts.stream().allMatch(x -> eq(x.get("max"), "0"))) {
        return true;
      }
    }
    for (Map<String, Object> k : kids.getOrDefault(id(e), List.of())) {
      String last = rpartition(id(k), ".")[2];
      if (eq(k.get("max"), "0") && !last.contains(":") && !List.of("id", "extension", "modifierExtension").contains(last)
          && search("\\b" + java.util.regex.Pattern.quote(last.replace("[x]", "")) + "\\b", expr)) {
        return true;
      }
    }
    return false;
  }

  record DatatypeRules(Set<String> urls, Set<Object> keys, Set<String> purls, Set<Object> pkeys) {
  }

  /**
   * The core datatypes and the datatype profiles of an element, each with the keys of the invariants they define on themselves:
   * (core urls, core keys, profile urls, profile keys). Core rules such as ref-1 on a Reference every use of the type carries.
   */
  DatatypeRules datatypeRules(Map<String, Object> e) {
    Set<String> urls = new HashSet<>();
    Set<String> purls = new HashSet<>();
    Set<Object> keys = new HashSet<>();
    Set<Object> pkeys = new HashSet<>();
    List<String> todo = new ArrayList<>();
    for (Object t : list(e, "type")) {
      if (!eq(get(t, "code"), "Extension")) {
        todo.add("http://hl7.org/fhir/StructureDefinition/" + str(get(t, "code")));
        for (Object u : list(t, "profile")) {
          todo.add(split(str(u), "|").get(0));
        }
      }
    }
    while (!todo.isEmpty()) {
      String url = todo.remove(todo.size() - 1);
      if (urls.contains(url) || purls.contains(url)) {
        continue;
      }
      boolean core = url.startsWith("http://hl7.org/fhir/StructureDefinition/");
      (core ? urls : purls).add(url);
      Map<String, Object> sdu = or(b.sdByUrl(url), new LinkedHashMap<>());
      if (in(sdu.get("kind"), List.of("complex-type", "primitive-type"))) {
        Object holder = or(sdu.get("snapshot"), sdu.get("differential"), new LinkedHashMap<>());
        Object el0s = or(get(holder, "element"), listOf(new LinkedHashMap<String, Object>()));
        for (Object c : list(L(el0s).get(0), "constraint")) {
          (core ? keys : pkeys).add(get(c, "key"));
        }
        if (T(sdu.get("baseDefinition"))) {
          todo.add(split(str(sdu.get("baseDefinition")), "|").get(0));
        }
      }
    }
    pkeys.removeAll(keys);
    return new DatatypeRules(urls, keys, purls, pkeys);
  }

  /** Datatype profiles the element's type names, e.g. an Identifier profile; core ones such as SimpleQuantity add nothing. */
  List<String> typeProfiles(Map<String, Object> e) {
    List<String> types = types(e);
    if (types.size() != 1 || types.get(0).equals("Extension") || !TYPE_MAP.containsKey(types.get(0))) {
      return new ArrayList<>();
    }
    List<String> out = new ArrayList<>();
    for (Map<String, Object> t : maps(e, "type")) {
      for (Object p : list(t, "profile")) {
        if (!str(p).startsWith("http://hl7.org/fhir/StructureDefinition/")) {
          out.add(split(str(p), "|").get(0));
        }
      }
    }
    return dedupe(out);
  }

  /** Datatype profiles worth naming on the field: a choice of several, or one that fixes a part, such as an identifier system. */
  List<String> namedProfiles(Map<String, Object> e) {
    List<String> profs = !types(e).equals(List.of("Reference")) ? typeProfiles(e) : new ArrayList<>();
    if (profs.size() == 1) {
      List<Map<String, Object>> pels = elements(b.sdByUrl(profs.get(0)), "snapshot");
      for (Map<String, Object> x : pels.subList(Math.min(1, pels.size()), pels.size())) {
        if (fixedValue(x) != null && !id(x).endsWith(".url")) {
          return profs;
        }
      }
      return new ArrayList<>();
    }
    return profs;
  }

  record Frame(Map<String, Map<String, Object>> els, String base) {
  }

  static Map<String, Map<String, Object>> indexById(List<Map<String, Object>> els) {
    Map<String, Map<String, Object>> out = new LinkedHashMap<>();
    for (Map<String, Object> x : els) {
      out.put(id(x), x);
    }
    return out;
  }

  /**
   * Where a field drawn as one has its parts constrained: the element, the choice element of a type slice, an extension's value,
   * and the datatype profile of the element's type.
   */
  List<Frame> frames(String eid) {
    if (framesCache.containsKey(eid)) {
      return framesCache.get(eid);
    }
    Map<String, Object> e = or(byId.get(eid), new LinkedHashMap<>());
    List<Frame> out = new ArrayList<>();
    if (typeCodes(e).equals(List.of("Extension"))) {
      String vid = eid + ".value[x]";
      if (byId.containsKey(vid)) {
        out.add(new Frame(byId, vid));
        for (Map<String, Object> k : kidsOf(vid)) {
          if (isSlice(id(k)) && !eq(k.get("max"), "0")) {
            out.add(new Frame(byId, id(k)));
          }
        }
      }
      List<Map<String, Object>> xels = elements(extSd(e), "snapshot");
      if (!xels.isEmpty()) {
        Map<String, Map<String, Object>> xb = indexById(xels);
        String xvid = id(xels.get(0)) + ".value[x]";
        for (String x : xb.keySet()) {
          if ((x.equals(xvid) || x.startsWith(xvid + ":") && !x.substring(xvid.length()).contains(".")) && !eq(xb.get(x).get("max"), "0")) {
            out.add(new Frame(xb, x));
          }
        }
      }
    } else {
      out.add(new Frame(byId, eid));
      String[] hl = rpartition(eid, ".");
      if (hl[2].contains(":") && split(hl[2], ":").get(0).endsWith("[x]")) {
        out.add(new Frame(byId, hl[0] + "." + split(hl[2], ":").get(0)));
      }
      List<String> profs = typeProfiles(e);
      List<Map<String, Object>> pels = profs.size() == 1 ? elements(b.sdByUrl(profs.get(0)), "snapshot") : List.of();
      if (!pels.isEmpty()) {
        out.add(new Frame(indexById(pels), id(pels.get(0))));
      }
    }
    framesCache.put(eid, out);
    return out;
  }

  /** Values the profile fixes for a part of a field drawn as one (rel such as 'system' or 'identifier.system'). */
  List<Object> fixedParts(String eid, String rel) {
    for (Frame f : frames(eid)) {
      List<Object> v = partValues(f.els(), f.base(), rel);
      if (!v.isEmpty()) {
        return v;
      }
    }
    return new ArrayList<>();
  }

  Object fixedPart(String eid, String rel) {
    List<Object> v = fixedParts(eid, rel);
    return v.isEmpty() ? null : v.get(0);
  }

  Object fixedPart(String eid) {
    return fixedPart(eid, "");
  }

  /** A part's fixed value, put together from the values fixed on its own parts when it has none as a whole. */
  Object fixedTree(String eid, String rel) {
    Object v = fixedPart(eid, rel);
    if (v != null) {
      return v;
    }
    Map<String, Object> out = new LinkedHashMap<>();
    for (Frame f : frames(eid)) {
      String pre = f.base() + "." + rel + ".";
      for (String k : f.els().keySet()) {
        if (!k.startsWith(pre)) {
          continue;
        }
        String sub = k.substring(pre.length());
        Map<String, Object> el = f.els().get(k);
        if (!out.containsKey(sub) && !sub.contains(".") && !sub.contains(":") && !sub.equals("id") && !sub.equals("extension") && !eq(el.get("max"), "0")) {
          Object x = fixedTree(eid, rel + "." + sub);
          if (x != null) {
            out.put(sub, eq(get(or(el.get("base"), el), "max"), "1") || x instanceof List ? x : listOf(x));
          }
        }
      }
    }
    return out.isEmpty() ? null : out;
  }

  /** A value that a pattern on an enclosing element fixes for this one, e.g. the use in a HumanName slice's pattern. */
  Object inherited(String eid) {
    List<String> segs = new ArrayList<>();
    String cur = eid;
    while (true) {
      String par = parentId(cur);
      if (par.isEmpty() || par.equals(id(els.get(0)))) {
        return null;
      }
      if (!isSlice(cur)) {
        String name = rpartition(cur, ".")[2];
        if (name.endsWith("[x]")) {
          return null;
        }
        segs.add(0, name);
      }
      Object fv = fixedValue(byId.get(par));
      if (fv instanceof Map) {
        Object v = fv;
        for (String s : segs) {
          v = v instanceof Map ? M(v).get(s) : null;
        }
        if (v != null) {
          return v;
        }
      }
      cur = par;
    }
  }

  /** The code or identifier systems the profile fixes for a field drawn as one, e.g. on Reference.identifier.system. */
  List<String> fixedSystems(Map<String, Object> e) {
    String eid = id(e);
    List<String> types = types(e);
    if (types.equals(List.of("Extension"))) {
      types = (List<String>) extensionInfo(e)[0];
    }
    String code = types.size() == 1 ? types.get(0) : null;
    List<Object> out;
    if ("CodeableConcept".equals(code) || "CodeableReference".equals(code)) {
      String rel = code.equals("CodeableReference") ? "concept.coding" : "coding";
      out = new ArrayList<>(fixedParts(eid, rel + ".system"));
      for (Frame f : frames(eid)) {
        String pre = f.base() + "." + rel + ":";
        for (Map.Entry<String, Map<String, Object>> en : f.els().entrySet()) {
          String k = en.getKey();
          if (k.startsWith(pre) && !k.substring(pre.length()).contains(".") && !eq(en.getValue().get("max"), "0")) {
            out.addAll(partValues(f.els(), k, "system"));
          }
        }
      }
    } else {
      String rel = "Reference".equals(code) ? "identifier.system" : "system";
      out = new ArrayList<>(fixedParts(eid, rel));
      List<String> profs = typeProfiles(e);
      if (out.isEmpty() && profs.size() > 1) {
        for (String p : profs) {
          List<Map<String, Object>> pels = elements(b.sdByUrl(p), "snapshot");
          if (!pels.isEmpty()) {
            out.addAll(partValues(indexById(pels), id(pels.get(0)), rel));
          }
        }
      }
    }
    List<String> res = new ArrayList<>();
    for (Object x : dedupe(out)) {
      if (x instanceof String) {
        res.add((String) x);
      }
    }
    return res;
  }

  List<Map<String, Object>> childFixed(String eid, boolean optional) {
    List<Map<String, Object>> out = new ArrayList<>();
    List<String> cids = new ArrayList<>();
    cids.add(eid + ".coding");
    for (Map<String, Object> c : kidsOf(eid + ".coding")) {
      if (isSlice(id(c))) {
        cids.add(id(c));
      }
    }
    for (String cid : cids) {
      Map<String, Object> ce = byId.get(cid);
      if (!T(ce) || eq(ce.get("max"), "0") || (!cid.equals(eid + ".coding") && (num(ce, "min", 0) < 1) != optional)
        || (optional && cid.equals(eid + ".coding"))) {
        continue;
      }
      Object fv = fixedValue(ce);
      Object code = fv instanceof Map ? get(fv, "code") : fixedValue(byId.get(cid + ".code"));
      if (code instanceof String) {
        Object system = fv instanceof Map ? get(fv, "system") : fixedValue(byId.get(cid + ".system"));
        Object display = or(fv instanceof Map ? get(fv, "display") : null, fixedValue(byId.get(cid + ".display")));
        Map<String, Object> c = dict("system", system, "code", code);
        if (display instanceof String && T(display)) {
          c.put("display", display);
        }
        out.add(c);
      }
    }
    return out;
  }

  // Python's `a or b.display(s, c)`: display has caching side effects, so it runs only when needed
  Object dispOr(Object first, Object system, Object code) {
    return T(first) ? first : b.display(system, code);
  }

  Object dispOr(Object first, Object system, Object code, Object last) {
    if (T(first)) {
      return first;
    }
    Object d = b.display(system, code);
    return T(d) ? d : last;
  }

  /** (x or [''])[0] on a type's profile or targetProfile. */
  static String first0(Object v) {
    if (!T(v)) {
      return "";
    }
    if (v instanceof List) {
      return str(L(v).get(0));
    }
    return head(str(v), 1);
  }

  static Map<String, Object> type0(Map<String, Object> e) {
    Object t = get(e, "type", listOf(new LinkedHashMap<String, Object>()));
    return M(L(t).get(0));
  }

  List<Object[]> partBinding(String eid, String typ) {
    Map<String, Object> base = b.sdByUrl("http://hl7.org/fhir/StructureDefinition/" + typ);
    Map<Object, Object> baseVs = null;
    if (T(base)) {
      baseVs = new HashMap<>();
      for (Map<String, Object> x : elements(base, "snapshot")) {
        baseVs.put(x.get("path"), split(str(get(or(x.get("binding"), new LinkedHashMap<>()), "valueSet", "")), "|").get(0));
      }
    }
    List<Object[]> out = new ArrayList<>();
    for (Map<String, Object> c : kidsOf(eid)) {
      String name = rpartition(str(c.get("path")), ".")[2];
      List<Map<String, Object>> xs = new ArrayList<>();
      xs.add(c);
      xs.add(or(byId.get(id(c) + ".coding"), new LinkedHashMap<>()));
      for (Map<String, Object> k : kidsOf(id(c))) {
        if (isSlice(id(k)) && num(k, "min", 0) >= 1) {
          xs.add(k);
        }
      }
      for (Map<String, Object> x : xs) {
        Object vs = get(or(x.get("binding"), new LinkedHashMap<>()), "valueSet");
        if (!T(vs) || !PART_ORDER.contains(name) || eq(x.get("max"), "0")) {
          continue;
        }
        String u = split(str(vs), "|").get(0);
        boolean other = baseVs != null ? !eq(u, baseVs.get(typ + "." + name)) : b.localVs.containsKey(u);
        boolean taken = false;
        for (Object[] o : out) {
          if (o[1].equals(name)) {
            taken = true;
          }
        }
        if (other && !taken) {
          out.add(new Object[] {x.get("binding"), name});
        }
      }
    }
    out.sort((p, q) -> Integer.compare(PART_ORDER.indexOf(p[1]), PART_ORDER.indexOf(q[1])));
    return out;
  }

  /** Types, binding and reference targets of an extension's value; null if it has no value (a complex extension). */
  static Object[] extValue(List<Map<String, Object>> els, String base) {
    Map<String, Object> vx = null;
    for (Map<String, Object> x : els) {
      if (eq(x.get("id"), base + ".value[x]")) {
        vx = x;
        break;
      }
    }
    if (vx == null) {
      String rx = java.util.regex.Pattern.quote(base) + "\\.value[A-Z]\\w*";
      for (Map<String, Object> x : els) {
        if (fullmatch(rx, str(x.get("id"))) && T(x.get("type"))) {
          vx = x;
          break;
        }
      }
    }
    if (vx == null || eq(vx.get("max"), "0")) {
      return null;
    }
    List<Map<String, Object>> slices = new ArrayList<>();
    for (Map<String, Object> x : els) {
      String xid = str(x.get("id"));
      if (xid.startsWith(base + ".value[x]:") && !from(xid, len(base) + 9).contains(".") && T(x.get("type"))) {
        slices.add(x);
      }
    }
    List<Map<String, Object>> parts = new ArrayList<>();
    Set<Object> barred = new HashSet<>();
    for (Map<String, Object> x : slices) {
      if (!eq(x.get("max"), "0")) {
        parts.add(x);
      } else {
        barred.add(get(list(x, "type").get(0), "code"));
      }
    }
    if (list(vx, "type").size() > 10 && parts.isEmpty()) {
      for (Map<String, Object> x : els) {
        String xid = str(x.get("id"));
        if (xid.startsWith(base + ".extension:") && !from(xid, len(base) + 11).contains(".") && !eq(x.get("max"), "0")) {
          // a value left open beside sub-extensions, as a cross-version extension's is: the parts carry the value
          return null;
        }
      }
    }
    boolean usedVx = T(vx.get("type")) && (list(vx, "type").size() <= 10 || parts.isEmpty());
    List<Map<String, Object>> used = usedVx ? List.of(vx) : parts;
    List<String> types = new ArrayList<>();
    for (Map<String, Object> x : used) {
      for (Map<String, Object> t : maps(x, "type")) {
        Object c = t.get("code");
        if (!types.contains(c) && !barred.contains(c)) {
          types.add((String) c);
        }
      }
    }
    if (types.isEmpty() && T(vx.get("type"))) {
      return null;
    }
    Set<String> within = new HashSet<>();
    List<Map<String, Object>> owners = new ArrayList<>();
    owners.add(vx);
    owners.addAll(parts);
    for (Map<String, Object> x : owners) {
      for (String s : List.of(".coding", ".coding.code", ".code")) {
        within.add(str(x.get("id")) + s);
      }
    }
    Map<String, Object> part = null;
    for (Map<String, Object> x : parts) {
      if (T(x.get("binding"))) {
        part = x;
        break;
      }
    }
    Object binding = vx.get("binding");
    if (!T(binding) && part != null) {
      binding = with(M(part.get("binding")), "forType", get(list(part, "type").get(0), "code"));
    }
    if (!T(binding)) {
      binding = new LinkedHashMap<String, Object>();
      for (Map<String, Object> x : els) {
        if (within.contains(str(x.get("id"))) && T(x.get("binding"))) {
          binding = x.get("binding");
          break;
        }
      }
    }
    // coding slices that bind their own codings, the mandatory ones first, when the value as a whole has no binding
    List<Map<String, Object>> coded = new ArrayList<>();
    String vxId = str(vx.get("id"));
    for (Map<String, Object> x : els) {
      String xid = str(x.get("id"));
      if (xid.startsWith(vxId + ".coding:") && !from(xid, len(vxId) + 8).contains(".") && !eq(x.get("max"), "0")) {
        coded.add(x);
      }
    }
    coded.sort((x, y) -> Boolean.compare(num(x, "min", 0) < 1, num(y, "min", 0) < 1));
    List<Object[]> bound = new ArrayList<>();
    for (Map<String, Object> x : coded) {
      Object bx = x.get("binding");
      if (!T(bx)) {
        bx = new LinkedHashMap<>();
        for (Map<String, Object> y : els) {
          if (eq(y.get("id"), str(x.get("id")) + ".code") && T(y.get("binding"))) {
            bx = y.get("binding");
            break;
          }
        }
      }
      if (T(get(bx, "valueSet"))) {
        bound.add(new Object[] {x, bx});
      }
    }
    if (!T(get(binding, "valueSet")) && !bound.isEmpty()) {
      binding = with(M(bound.get(0)[1]), "codingSlices", bound);
    }
    Map<Object, Map<String, Object>> byType = new HashMap<>();
    for (Map<String, Object> x : parts) {
      if (list(x, "type").size() == 1) {
        byType.put(get(list(x, "type").get(0), "code"), x);
      }
    }
    List<Object> targets = new ArrayList<>();
    for (Map<String, Object> x : used) {
      for (Map<String, Object> t : maps(x, "type")) {
        if (barred.contains(t.get("code"))) {
          continue;
        }
        Object src = t;
        if (usedVx) {
          Map<String, Object> bt = byType.get(t.get("code"));
          src = bt != null && bt.containsKey("type") ? L(bt.get("type")).get(0) : t;
        }
        targets.addAll(list(src, "targetProfile"));
      }
    }
    return new Object[] {types, binding, targets};
  }

  Map<String, Object> extSd(Map<String, Object> e) {
    return b.sdByUrl(first0(get(type0(e), "profile")));
  }

  Object[] extensionInfo(Map<String, Object> e) {
    String eid = id(e);
    Object[] info = extValue(els, eid);
    info = info != null && T(info[0]) ? info : null;
    Map<String, Object> ext = info != null ? null : extSd(e);
    List<Map<String, Object>> xels = elements(ext, "snapshot");
    if (!xels.isEmpty() && info == null) {
      info = extValue(xels, id(xels.get(0)));
    }
    if (info == null && xels.isEmpty()) {
      // an extension whose definition is not loaded takes its type from the example
      String url = str(or(first0(get(type0(e), "profile")), ""));
      if (T(url) && b.missing.add(url)) {
        b.warnEach(pid + ": extension " + url + " not found; add the package that defines it");
      }
      String seen = exampleType(eid);
      if (T(seen)) {
        return new Object[] {listOf(seen), new LinkedHashMap<String, Object>(), new ArrayList<>()};
      }
    }
    return info != null ? info : new Object[] {listOf("string"), new LinkedHashMap<String, Object>(), new ArrayList<>()};
  }

  /** Sub-extension nodes of an extension that has parts instead of a value. */
  List<Map<String, Object>> complexExtension(Map<String, Object> e) {
    Map<String, Object> ext = extSd(e);
    List<Map<String, Object>> xels = elements(ext, "snapshot");
    if (xels.isEmpty() || extStack.contains(ext.get("url"))) {
      return null;
    }
    String root = id(xels.get(0));
    if (extValue(xels, root) != null) {
      return null;
    }
    String eid = id(e);
    List<Object> merged = new ArrayList<>();
    for (Map<String, Object> x : xels) {
      String mine = eid + from(id(x), len(root));
      merged.add(byId.containsKey(mine) ? with(byId.get(mine), "id", x.get("id"), "path", x.get("path")) : x);
    }
    // parts the profile constrains below what the extension definition lists, e.g. a sub-extension's value[x].coding.code
    Set<String> known = new HashSet<>();
    for (Map<String, Object> x : xels) {
      known.add(id(x));
    }
    for (Map<String, Object> x : els) {
      if (id(x).startsWith(eid + ".") && !known.contains(root + from(id(x), len(eid)))) {
        merged.add(with(x, "id", root + from(id(x), len(eid)), "path", str(xels.get(0).get("path")) + from(str(x.get("path")), len(str(e.get("path"))))));
      }
    }
    Profile sub = new Profile(b, str(ext.get("id")), new LinkedHashMap<>(), with(ext, "snapshot", dict("element", merged)));
    sub.extStack = new ArrayList<>(extStack);
    sub.extStack.add((String) ext.get("url"));
    sub.everything = everything;
    List<Object> objs = T(example) ? resolve(listOf(example), pathSegs(eid), root(eid)) : new ArrayList<>();
    if (!objs.isEmpty()) {
      List<Object> exts = new ArrayList<>();
      for (Object o : objs) {
        if (o instanceof Map) {
          exts.addAll(list(o, "extension"));
        }
      }
      sub.example = dict("extension", exts, "contained", get(example, "contained", new ArrayList<>()), "language", example.get("language"));
      b.copies.put(new Id(sub.example), example);
    } else {
      sub.example = null;
    }
    List<Map<String, Object>> out = new ArrayList<>();
    for (Map<String, Object> c : sub.children(root)) {
      if (!isSlice(id(c)) || eq(c.get("max"), "0") || isTypeMarker(sub.byId, id(c))) {
        continue;
      }
      Map<String, Object> n = sub.node(id(c));
      walk(n, x -> {
        if (T(x.get("path"))) {
          x.put("path", eid + from(str(x.get("path")), len(root)));
        }
      });
      out.add(n);
    }
    if (sub.example != null) {
      b.copies.remove(new Id(sub.example));
    }
    return out;
  }

  Map<Object, Object> addBinding(Map<String, Object> n, Map<String, Object> binding, Object on, Object system) {
    String full = str(binding.get("valueSet"));
    String[] uv = partition(full, "|");
    String url = uv[0];
    String version = uv[2];
    Map<String, Object> vs = b.expansions.get(url);
    if (!T(vs)) {
      vs = b.packageExpansion(b.packages().containsKey(full) ? full : url);
    }
    Map<String, Object> v0 = or(vs, new LinkedHashMap<>());
    Object strength = get(binding, "strength", "");
    String title = tidyTitle(str(or(v0.get("title"), v0.get("name"), b.implicitTitle(url), vsName(url, binding))));
    Map<String, Object> nvs = dict("title", title, "strength", strength, "url", url);
    n.put("vs", nvs);
    if (b.localVs.containsKey(url)) {
      nvs.put("page", "ValueSet-" + str(b.localVs.get(url)) + ".html");
    } else if (T(b.webPage(url, version)) || match("https?://", url) != null) {
      nvs.put("href", or(b.webPage(url, version), url));
    }
    // an additional binding to the main value set says nothing more, unless it comes with a condition or a note
    List<Object> also = new ArrayList<>();
    for (Map<String, Object> a : additionalBindings(binding)) {
      if (T(a.get("valueSet"))) {
        Map<String, Object> x = additionalBinding(a);
        if (!partition(str(a.get("valueSet")), "|")[0].equals(url) || T(x.get("when")) || T(x.get("note"))) {
          also.add(x);
        }
      }
    }
    if (!also.isEmpty()) {
      nvs.put("also", also);
    }
    // a part's name, or a coding slice's label
    Object onText = on != null && PART_ORDER.contains(on) ? humanize(str(on)) : on;
    if (T(on)) {
      nvs.put("on", onText);
    }
    List<Map<String, Object>> contains = new ArrayList<>();
    for (Map<String, Object> c : flattenContains(get(get(v0, "expansion", new LinkedHashMap<>()), "contains", new ArrayList<>()))) {
      if (!c.containsKey("code")) {
        contains.add(c);
        continue;
      }
      Object sy = c.get("system");
      Object code = c.get("code");
      boolean ours = c.get("display") == null;
      if (!ours) {
        ours = T(b.display(sy, code)) && b.hasLang(sy, code);
      }
      Object own = !LANG.get().equals(DEFAULT_LANG.get()) ? designated(c) : null;
      contains.add(with(c, "display", T(own) ? own : ours ? b.display(sy, code) : c.get("display")));
    }
    Object t0 = get(get(v0, "expansion", new LinkedHashMap<>()), "total");
    long total = T(t0) ? (long) num(t0) : contains.size();
    boolean trunc = truncated(vs);
    if (!trunc) {
      for (Map<String, Object> c : contains) {
        if (unusable(c)) {
          total--;
        }
      }
    }
    boolean otherSystem = false;
    if (T(system)) {
      for (Map<String, Object> c : contains) {
        if (c.containsKey("code") && !eq(c.get("system"), system)) {
          otherSystem = true;
          break;
        }
      }
    }
    if (otherSystem) {
      List<Map<String, Object>> keep = new ArrayList<>();
      for (Map<String, Object> c : contains) {
        if (eq(c.get("system"), system)) {
          keep.add(c);
        }
      }
      contains = keep;
      total = usable(contains);
      b.display(system, "");
    } else if (trunc && total <= contains.size()) {
      total = usable(contains);
    }
    Integer cc = T(system) ? b.completeCache.get(system) : null;
    boolean complete = cc != null && cc == total;
    long dropped = contains.size() - usable(contains);
    boolean upto = trunc && dropped > 0 && !complete && total > contains.size();
    if (upto) {
      total -= dropped;
    }
    Object count;
    if (upto) {
      count = "up to " + total;
    } else if (trunc && total <= contains.size() && !complete) {
      count = total != 0 ? total + "+" : "";
    } else {
      count = total;
    }
    // an example value set's codes are suggestions, not allowed values
    boolean listable = count instanceof Long && total <= MAX_VALUES && !eq(strength, "example");
    nvs.put("total", count);
    List<Map<String, Object>> usable = new ArrayList<>();
    for (Map<String, Object> c : contains) {
      if (!unusable(c)) {
        usable.add(c);
      }
    }
    List<Object> shown = new ArrayList<>();
    for (Map<String, Object> c : usable) {
      shown.add(or(c.get("display"), c.get("code")));
    }
    Map<String, List<Integer>> same = new LinkedHashMap<>();
    for (int i = 0; i < shown.size(); i++) {
      same.computeIfAbsent(casefold(str(shown.get(i))), z -> new ArrayList<>()).add(i);
    }
    Map<String, String> names = new HashMap<>();
    Map<K, Object> labelsBy = new HashMap<>();
    for (List<Integer> group : same.values()) {
      List<Map<String, Object>> cs = new ArrayList<>();
      Set<K> keys = new HashSet<>();
      Set<Object> codesIn = new HashSet<>();
      for (int i : group) {
        Map<String, Object> c = usable.get(i);
        cs.add(c);
        keys.add(new K(c.get("system"), c.get("code")));
        codesIn.add(c.get("code"));
      }
      if (group.size() < 2 || keys.size() < 2) {
        continue;
      }
      // options that read the same are told apart by their code, or their code system when the codes match too;
      // codes that mean nothing to a reader, as UUIDs, by their parent concepts when those differ
      List<Object> ups = new ArrayList<>();
      for (Map<String, Object> c : cs) {
        Object up = b.parentCode(c.get("system"), c.get("code"));
        ups.add(T(up) ? b.display(c.get("system"), up) : null);
      }
      boolean opaque = cs.stream().allMatch(c -> OPAQUE_CODE.matcher(str(c.get("code"))).matches()) && ups.stream().allMatch(Py::T)
        && new HashSet<>(ups).size() == ups.size();
      List<Object> tags = new ArrayList<>();
      for (int j = 0; j < group.size(); j++) {
        Map<String, Object> c = cs.get(j);
        if (eq(shown.get(group.get(j)), c.get("code")) || codesIn.size() < cs.size()) {
          String sy = str(or(c.get("system"), ""));
          if (!names.containsKey(sy)) {
            String name = !sy.isEmpty() ? str(or(SYSTEM_NAMES.get(sy), b.systemTitle(sy))) : "";
            names.put(sy, match("(https?|urn):", name) != null ? rpartition(rstrip(name, "/"), "/")[2] : name);
          }
          tags.add(names.get(sy));
        } else {
          tags.add(opaque ? ups.get(j) : c.get("code"));
        }
      }
      if (new HashSet<>(tags).size() < 2) {
        continue; // codes that differ only by case already read apart
      }
      for (int j = 0; j < group.size(); j++) {
        if (T(tags.get(j))) {
          int i = group.get(j);
          shown.set(i, str(shown.get(i)) + " (" + str(tags.get(j)) + ")");
          labelsBy.put(new K(cs.get(j).get("system"), cs.get(j).get("code")), shown.get(i));
        }
      }
    }
    List<Object> vals = (List<Object>) n.computeIfAbsent("values", z -> new ArrayList<>());
    // identifier or code system URIs mean nothing to a reader; the value set link says where they come from
    boolean systemUris = "system".equals(on) && contains.stream().filter(c -> c.containsKey("code"))
        .allMatch(c -> str(c.get("code")).matches("(?s)(https?|urn):.*"));
    if (systemUris) {
      // nothing to list
    } else if (T(on) && !shown.isEmpty() && listable) {
      vals.add(str(onText) + ": " + joinS(", ", shown));
    } else if (!shown.isEmpty() && listable) {
      List<Object> scores = new ArrayList<>();
      for (Map<String, Object> c : contains) {
        if (!unusable(c)) {
          scores.add(c.containsKey("ordinal") ? c.get("ordinal") : ordinal(c));
        }
      }
      boolean anyScore = false;
      for (int i = 0; i < shown.size(); i++) {
        Object o = scores.get(i);
        vals.add(o != null ? str(shown.get(i)) + " (" + fmtG(o) + ")" : shown.get(i));
        anyScore |= o != null;
      }
      if (anyScore) {
        Map<String, Object> sc = new LinkedHashMap<>();
        for (int i = 0; i < shown.size(); i++) {
          if (scores.get(i) != null) {
            sc.put(str(shown.get(i)), scores.get(i));
          }
        }
        n.put("scores", sc);
      }
    }
    if (vals.isEmpty()) {
      // the binding line names the value set and its size
      n.remove("values");
    }
    if (!shown.isEmpty()) {
      List<Object> opts = new ArrayList<>(Py.head(shown, MAX_OPTIONS));
      n.put("options", opts);
      if (total > opts.size()) {
        n.put("more", total - opts.size());
      }
      if (shown.size() > MAX_OPTIONS) {
        nvs.put("codes", codeList(b.codeLists, url, shown));
      }
    }
    Map<Object, Set<Object>> codes = new LinkedHashMap<>();
    for (Map<String, Object> c : contains) {
      if (c.containsKey("code")) {
        K k = new K(c.get("system"), c.get("code"));
        codes.computeIfAbsent(c.get("code"), z -> new HashSet<>()).add(labelsBy.containsKey(k) ? labelsBy.get(k) : c.get("display"));
      }
    }
    // a code two systems of the value set share, with different displays, is left to the example's own system
    Map<Object, Object> out = new LinkedHashMap<>();
    for (Map.Entry<Object, Set<Object>> en : codes.entrySet()) {
      if (en.getValue().size() == 1) {
        out.put(en.getKey(), en.getValue().iterator().next());
      }
    }
    return out;
  }

  private static long usable(List<Map<String, Object>> cs) {
    long k = 0;
    for (Map<String, Object> c : cs) {
      if (!unusable(c)) {
        k++;
      }
    }
    return k;
  }

  private static String joinS(String sep, List<Object> xs) {
    List<String> parts = new ArrayList<>();
    for (Object x : xs) {
      parts.add(str(x));
    }
    return String.join(sep, parts);
  }

  /** An R5 binding.additional entry: its value set, purpose and the condition (usage) under which it applies. */
  Map<String, Object> additionalBinding(Map<String, Object> a) {
    String full = str(a.get("valueSet"));
    String[] uv = partition(full, "|");
    String url = uv[0];
    String version = uv[2];
    Map<String, Object> vs = b.expansions.get(url);
    if (!T(vs)) {
      vs = b.packageExpansion(b.packages().containsKey(full) ? full : url);
    }
    vs = or(vs, new LinkedHashMap<>());
    String implicit = implicitSystem(url);
    Object title = tidyTitle(str(or(vs.get("title"), vs.get("name"), b.implicitTitle(url), vsName(url, a))));
    Map<String, Object> out = dict("title", title, "strength", get(a, "purpose", ""));
    Object doc = a.get("documentation");
    Object note = or(a.get("shortDoco"), len(str(or(doc, ""))) <= 120 ? doc : "");
    if (T(note)) {
      out.put("note", note);
    }
    if (b.localVs.containsKey(url)) {
      out.put("page", "ValueSet-" + str(b.localVs.get(url)) + ".html");
    } else {
      String w = b.webPage(url, version);
      if (!T(w) && implicit != null) {
        w = b.webPage(implicit, null);
      }
      if (T(w)) {
        out.put("href", w);
      } else if (match("https?://", url) != null) {
        out.put("href", url);
      }
    }
    List<String> when = new ArrayList<>();
    for (Object u : list(a, "usage")) {
      Object path = get(or(get(u, "code"), new LinkedHashMap<>()), "code", "");
      Map<String, Object> el = null;
      for (Map<String, Object> x : els) {
        if (eq(x.get("id"), path)) {
          el = x;
          break;
        }
      }
      Object label = labels.get(path);
      if (!T(label)) {
        label = el != null && labelLike(el.get("label")) ? strip(str(el.get("label"))) : null;
      }
      if (!T(label)) {
        String ps = str(path);
        String tail = rpartition(ps, ".")[2];
        label = humanize(T(tail) ? tail : ps);
      }
      Object value = choice(M(u), "value");
      Map<Object, Object> codes = new LinkedHashMap<>();
      for (Map<String, Object> c : allCodings(value)) {
        if (c.containsKey("code")) {
          codes.put(c.get("code"), dispOr(c.get("display"), c.get("system"), c.get("code"), c.get("code")));
        }
      }
      when.add(str(label) + " is " + fmt(value, codes));
    }
    if (!when.isEmpty()) {
      out.put("when", String.join(" or ", when));
    }
    return out;
  }

  // ---------- example values ----------

  String exampleValue(String eid) {
    return exampleValue(eid, null, List.of());
  }

  String exampleValue(String eid, Map<Object, Object> codes, List<Object> systems) {
    String s = listing(exampleValues(eid, codes, systems, false));
    return s.isEmpty() ? null : s;
  }

  /** True when a value set's display of a code is that code's display in one of the value set's own systems. */
  private boolean namedInOwnSystem(List<Object> systems, Object code, Object shown) {
    for (Object s : systems) {
      if (eq(b.display(s, code), shown)) {
        return true;
      }
    }
    return false;
  }

  List<String> exampleValues(String eid) {
    return exampleValues(eid, null, List.of(), false, null);
  }

  List<String> exampleValues(String eid, Map<Object, Object> codesIn, List<Object> systems, boolean first) {
    return exampleValues(eid, codesIn, systems, first, null);
  }

  private static final String REF_RX = "(?<![\\w/.:#=?&-])(?:(?:[A-Z][A-Za-z]+/|#)[A-Za-z0-9.-]{1,64}(?:/_history/[A-Za-z0-9.-]{1,64})?|urn:uuid:[0-9a-fA-F-]{36})(?![\\w/.-])";

  /**
   * The example's values at eid, as written. With an opts map, a coded value whose code the form lists
   * under another name maps to that name there, so the form selects the listed option.
   */
  List<String> exampleValues(String eid, Map<Object, Object> codesIn, List<Object> systems, boolean first, Map<String, Object> opts) {
    if (!T(example)) {
      return new ArrayList<>();
    }
    List<Object> owners = new ArrayList<>();
    List<Object> vals = resolve(listOf(example), pathSegs(eid), root(eid), first, owners);
    String[] hk = rpartition(eid, ".");
    String head = hk[0];
    String key = hk[2];
    boolean allStr = true;
    for (Object v : vals) {
      allStr &= v instanceof String;
    }
    if (!vals.isEmpty() && allStr && T(head) && !key.contains(":") && !key.endsWith("[x]")) {
      List<Object> parents = head.contains(".") ? resolve(listOf(example), pathSegs(head), root(head), first) : listOf(example);
      boolean ok = parents.size() == vals.size();
      for (Object x : parents) {
        ok &= x instanceof Map && get(x, key) instanceof String;
      }
      if (ok) {
        List<Object> nv = new ArrayList<>();
        for (Object x : parents) {
          nv.add(langText(x, key));
        }
        vals = nv;
      }
    }
    Map<Object, Object> given = codesIn != null ? codesIn : new LinkedHashMap<>();
    Map<Object, Object> codes = new LinkedHashMap<>(given);
    Object lang = example.get("language");
    for (Object v : vals) {
      for (Map<String, Object> c : codingsIn(v)) {
        // the value set's display, as the form lists it, outranks the example's own, but not that of a code of the same name
        // from another system (NHI department 15 is not service type 15, Aromatherapy)
        if (T(given.get(c.get("code"))) && !(T(systems) && T(c.get("system")) && !systems.contains(c.get("system"))
          && namedInOwnSystem(systems, c.get("code"), given.get(c.get("code"))))) {
          continue;
        }
        String own = ownDisplay(c, lang);
        if (T(own)) {
          codes.put(c.get("code"), own);
        } else if (!T(codes.get(c.get("code")))) {
          Object d = b.display(c.get("system"), c.get("code"));
          if (T(d)) {
            codes.put(c.get("code"), d);
          }
        }
      }
      for (Map<String, Object> a : addresses(v)) {
        for (String k : List.of("city", "district", "state", "country")) {
          Object vs = null;
          for (Map<String, Object> x : els) {
            Object bv = get(or(x.get("binding"), new LinkedHashMap<>()), "valueSet");
            if (id(x).startsWith(eid) && id(x).endsWith("." + k) && T(bv)) {
              vs = bv;
              break;
            }
          }
          if (!T(vs)) {
            vs = b.addressVs(k);
          }
          if (a.get(k) instanceof String && T(vs) && !T(codes.get(a.get(k)))) {
            for (Object sys : b.vsSystems(split(str(vs), "|").get(0))) {
              Object d = b.display(sys, a.get(k));
              if (T(d)) {
                codes.put(a.get(k), d);
                break;
              }
            }
          }
        }
      }
      if (v instanceof Map && get(v, "type") instanceof String && has(v, "amount") && !T(codes.get(get(v, "type")))) {
        codes.put(get(v, "type"), b.display("http://hl7.org/fhir/price-component-type", get(v, "type")));
      }
      if (v instanceof Map && has(v, "url")) {
        for (Map.Entry<String, Object> en : M(v).entrySet()) {
          if (en.getKey().startsWith("value")) {
            v = en.getValue();
            break;
          }
        }
      }
      if (v instanceof String && !T(codes.get(v))) {
        for (Object sys : systems) {
          Object d = b.display(sys, v);
          if (T(d)) {
            codes.put(v, d);
            break;
          }
        }
      }
    }
    List<String> out = new ArrayList<>();
    Set<K> keys = new HashSet<>();
    List<String> types = types(byIdOr(eid));
    boolean literal = rpartition(eid, ".")[2].equals("url") || !types.isEmpty() && Set.of("uri", "url").containsAll(types);
    // an identifier's value is the data itself, even when it reads like a link
    boolean ident = types.contains("Identifier") || types(byIdOr(rpartition(eid, ".")[0])).contains("Identifier");
    for (int vi = 0; vi < vals.size(); vi++) {
      Object v = vals.get(vi);
      Object owner = owners.get(vi);
      // an extension holding an identifier gives its value as is, like an identifier element (urn:uuid:...)
      boolean heldIdent = v instanceof Map && has(v, "url") && get(v, "valueIdentifier") instanceof Map;
      if (v instanceof Map && has(v, "url") && (choice(M(v), "value") instanceof String || get(v, "valueReference") instanceof Map || heldIdent)) {
        v = choice(M(v), "value");
      }
      if (v instanceof String && types.contains("markdown")) {
        // markdown as the plain text it stands for
        v = String.join(" ", splitWs(str(plain(v))));
      }
      Map<String, Object> res = null;
      if (v instanceof Map && get(v, "resourceType") instanceof String) {
        res = M(v);
      } else if (v instanceof Map && get(v, "resource") instanceof Map && get(get(v, "resource"), "resourceType") instanceof String) {
        res = getm(v, "resource");
      }
      String s;
      String canon;
      if (res != null) {
        boolean inside = false;
        if (res == v) {
          for (Object c : asListOf(get(example, "contained"))) {
            if (c == res || eq(c, res)) {
              inside = true;
              break;
            }
          }
        }
        s = b.summarize(res, inside ? example : null);
        if (!T(s)) {
          s = humanize(str(res.get("resourceType")));
        }
      } else if (v instanceof String && (types.equals(List.of("base64Binary"))
          || len((String) v) >= 100 && fullmatch("[A-Za-z0-9+/]+={0,2}", (String) v))) {
        s = dataSize((long) len((String) v) * 3 / 4) + " of data";
      } else if (v instanceof String && literal) {
        s = (String) v;
      } else if (!rpartition(eid, ".")[2].equals("url") && T(canon = b.canonical(v))) {
        s = b.describe(canon, null);
      } else if (v instanceof String && fullmatch("https?://\\S+/[A-Z][A-Za-z]+/[A-Za-z0-9.-]{1,64}", (String) v) && b.findInstance((String) v, example) != null) {
        // a link written as the record's address (an R4 canonical to an ObservationDefinition without a url)
        s = b.describe((String) v, example);
      } else if (v instanceof Map && get(v, "reference") instanceof String && !has(v, "expression") && (!T(get(v, "display"))
          || eq(get(v, "display"), rpartition((String) get(v, "reference"), "/")[2])
          || eq(get(v, "display"), get(b.findInstance((String) get(v, "reference"), example), "id")))) {
        // a display that only repeats the record's id says nothing about it
        s = or(b.describe((String) get(v, "reference"), example), targetKind(eid, M(v)));
      } else if (v instanceof Map && get(v, "reference") instanceof Map && !T(get(get(v, "reference"), "display")) && has(get(v, "reference"), "reference")) {
        s = or(b.describe(str(get(get(v, "reference"), "reference")), example), targetKind(eid, getm(v, "reference")));
        if (T(get(v, "concept"))) {
          s = T(s) ? fmt(get(v, "concept"), codes) + " (" + s + ")" : fmt(get(v, "concept"), codes);
        }
      } else if (v instanceof Map && get(v, "identifier") instanceof Map && !T(get(v, "reference")) && !T(get(v, "display"))) {
        // a reference by identifier: the record in the guide that has it, else what kind of record with which identifier
        Map<String, Object> found = b.findIdentified(getm(v, "identifier"), get(v, "type"), example);
        s = found != null ? b.summarize(found, null) : null;
        if (!T(s)) {
          s = strip(targetKind(eid, M(v)) + " " + fmt(get(v, "identifier"), codes));
        }
      } else if (ident || heldIdent) {
        s = fmt(v, codes);
      } else {
        // references inside a value, but not the ones a search query names (author=Practitioner/1)
        String f = fmt(v, codes);
        s = f == null ? null : sub(REF_RX, m -> {
          String d = b.describe(m.group(0), example);
          return T(d) ? d : m.group(0).startsWith("#") || m.group(0).startsWith("urn:") ? "" : m.group(0);
        }, f);
        // a reference that resolved to nothing leaves no empty item behind
        s = s == null ? null : sub("^(?:, )+|(?:, )+$", "", sub(", (?:, )+", ", ", s));
      }
      s = s == null ? null : clip(s);
      // different records that read the same stay apart, as a form holds one link for each; so do links to one record that read differently,
      // and the values of different repetitions of what holds them, so they line up with their siblings' values (ingredient and strength)
      Object ref = null;
      if (v instanceof Map) {
        Object r = get(v, "reference");
        ref = r instanceof String ? r : get(or(r, new LinkedHashMap<>()), "reference");
      }
      K dedupe = new K(res != null ? new K("record", new Id(res)) : ref instanceof String ? new K("ref", ref) : new K("in", new Id(owner)), s);
      if (T(s) && keys.add(dedupe)) {
        out.add(s);
      }
      Map<String, Object> concept = conceptOf(v);
      Object opt = null;
      if (concept != null) {
        for (Object c : list(concept, "coding")) {
          Object d = listed(c, given, systems);
          if (T(d)) {
            opt = d;
            break;
          }
        }
      }
      if (T(s) && opts != null && T(opt) && !eq(opt, s)) {
        opts.put(s, opt);
      }
    }
    return out;
  }

  /** The name the value set lists a coding under, when the coding is from that value set. */
  private static Object listed(Object c, Map<Object, Object> given, List<Object> systems) {
    if (!(c instanceof Map) || T(systems) && T(get(c, "system")) && !systems.contains(get(c, "system"))) {
      return null;
    }
    Object d = given.get(get(c, "code"));
    // a listed code without a display is listed as the code itself
    return d instanceof String ? d : given.containsKey(get(c, "code")) && d == null ? get(c, "code") : null;
  }

  /** The resource type a reference points to, in plain words: its own type, else the element's only target type. */
  String targetKind(String eid, Map<String, Object> ref) {
    String t = ref.get("type") instanceof String ? (String) ref.get("type") : null;
    if (!T(t)) {
      Set<Object> kinds = new LinkedHashSet<>();
      for (Object x : list(byIdOr(eid), "type")) {
        for (Object u : list(x, "targetProfile")) {
          Object sdt = get(or(b.sdByUrl(str(u)), new LinkedHashMap<>()), "type");
          kinds.add(T(sdt) ? sdt : split(str(u), "|").get(0));
        }
      }
      t = kinds.size() == 1 ? str(kinds.iterator().next()) : null;
    }
    if (T(t)) {
      t = rpartition(rstrip(t, "/"), "/")[2];
    }
    return T(t) && !t.equals("Resource") ? humanize(t) : "";
  }

  /** Keep a leaf's first-repetition form values only when each repeating parent shows as a group above it. */
  void pruneFx(Map<String, Object> n, Set<Object> shown) {
    if (T(n.get("children"))) {
      Set<Object> next = new HashSet<>(shown);
      next.add(n.get("path"));
      for (Map<String, Object> c : maps(n, "children")) {
        pruneFx(c, next);
      }
    } else if (n.containsKey("fx")) {
      List<String> parts = split(str(n.get("path")), ".");
      for (int i = 2; i < parts.size(); i++) {
        String a = String.join(".", parts.subList(0, i));
        if (!shown.contains(a) && !in(get(byIdOr(a), "max", "1"), List.of("0", "1"))) {
          n.remove("fx");
          break;
        }
      }
    }
  }

  List<Object> resolve(List<Object> objs, List<String> segs, String prefix) {
    return resolve(objs, segs, prefix, false);
  }

  List<Object> resolve(List<Object> objs, List<String> segs, String prefix, boolean first) {
    return resolve(objs, segs, prefix, first, null);
  }

  /** The values at segs below objs; with an owners list, also the object each value sits in. */
  List<Object> resolve(List<Object> objs, List<String> segs, String prefix, boolean first, List<Object> owners) {
    List<Object> held = new ArrayList<>();
    for (int i = 0; i < segs.size(); i++) {
      String seg = segs.get(i);
      if (first) {
        objs = Py.head(objs, 1);
      }
      String[] ns = partition(seg, ":");
      String name = ns[0];
      String slc = ns[2];
      boolean extNext = i + 1 < segs.size() && List.of("extension", "modifierExtension").contains(split(segs.get(i + 1), ":").get(0));
      prefix = prefix + "." + seg;
      List<Object> nxt = new ArrayList<>();
      held = new ArrayList<>();
      for (Object o : objs) {
        if (!(o instanceof Map)) {
          continue;
        }
        Map<String, Object> om = M(o);
        List<Object> vals = new ArrayList<>();
        if (name.endsWith("[x]")) {
          String stem = name.substring(0, name.length() - 3);
          for (Map.Entry<String, Object> en : om.entrySet()) {
            String k = en.getKey();
            if (k.startsWith(stem) && isUpper(head(k.substring(stem.length()), 1)) && (slc.isEmpty() || k.equals(slc))) {
              vals.add(en.getValue());
            }
          }
        } else {
          Object v = om.get(name);
          if (extNext && om.containsKey("_" + name) && !(v instanceof Map) && !(v instanceof List && !L(v).isEmpty() && L(v).get(0) instanceof Map)) {
            v = om.get("_" + name);
          }
          vals = v instanceof List ? L(v) : v != null ? listOf(v) : new ArrayList<>();
        }
        if (!slc.isEmpty() && !name.endsWith("[x]")) {
          List<Object> keep = new ArrayList<>();
          for (Object v : vals) {
            if (matches(v, prefix)) {
              keep.add(v);
            }
          }
          List<Map<String, Object>> disc = maps(get(get(byIdOr(parentId(prefix)), "slicing", EMPTY), "discriminator", List.of()));
          if (keep.isEmpty() && !vals.isEmpty() && !disc.isEmpty() && disc.stream().allMatch(d -> str(get(d, "path", "")).startsWith("extension"))
              && vals.stream().noneMatch(x -> x instanceof Map)) {
            List<String> order = new ArrayList<>();
            for (Map<String, Object> k : kidsOf(parentId(prefix))) {
              if (isSlice(id(k))) {
                order.add(id(k));
              }
            }
            boolean any = false;
            for (Object x : vals) {
              for (String k : order) {
                any |= matches(x, k);
              }
            }
            if (!any) {
              // plain values without the extensions that tell the slices apart (first and middle given names): the slices take them in order
              int at = order.indexOf(prefix);
              if (0 <= at && at < vals.size()) {
                keep.add(vals.get(at));
              }
            }
          }
          vals = keep;
        } else if (i + 1 < segs.size() && !List.of("extension", "modifierExtension").contains(name) && !vals.isEmpty()) {
          // the parts of a sliced element's own entry show the repetitions no shown slice holds and shows this part of
          List<String> shown = new ArrayList<>();
          for (Map<String, Object> k : kidsOf(prefix)) {
            Map<String, Object> part = byId.get(id(k) + "." + segs.get(i + 1));
            if (isSlice(id(k)) && visible(k) && part != null && visible(part)) {
              shown.add(id(k));
            }
          }
          List<Object> keep = new ArrayList<>();
          for (Object v : vals) {
            if (shown.stream().noneMatch(k -> matches(v, k))) {
              keep.add(v);
            }
          }
          vals = keep;
        }
        nxt.addAll(vals);
        for (int j = 0; j < vals.size(); j++) {
          held.add(o);
        }
      }
      objs = nxt;
    }
    if (owners != null) {
      if (!segs.isEmpty()) {
        owners.addAll(held);
      } else {
        for (int j = 0; j < objs.size(); j++) {
          owners.add(null);
        }
      }
    }
    return objs;
  }

  /** A part of a slice that is not in the snapshot, read from the datatype profile of its nearest listed ancestor. */
  Map<String, Object> typeProfileElement(String sliceId, String rel) {
    List<String> parts = split(rel, ".");
    for (int k = parts.size() - 1; k >= 0; k--) {
      List<String> o = new ArrayList<>();
      o.add(sliceId);
      o.addAll(parts.subList(0, k));
      Map<String, Object> owner = byIdOr(String.join(".", o));
      String rest = String.join(".", parts.subList(k, parts.size()));
      for (Map<String, Object> t : maps(owner, "type")) {
        Map<String, Object> tsd = b.sdByUrl(first0(t.get("profile")));
        Map<Object, Map<String, Object>> tels = new HashMap<>();
        for (Map<String, Object> x : elements(tsd, "snapshot")) {
          tels.put(x.get("id"), x);
        }
        Map<String, Object> hit = tels.get(str(t.get("code")) + "." + rest);
        if (!T(hit)) {
          hit = tels.get(str(t.get("code")) + "." + rest + "[x]");
        }
        if (T(hit)) {
          return hit;
        }
      }
    }
    return null;
  }

  boolean matches(Object v, String sliceId) {
    Map<String, Object> e = byId.get(sliceId);
    if (e == null || !(v instanceof Map)) {
      return false;
    }
    List<String> ps = split(str(e.get("path")), ".");
    if (List.of("extension", "modifierExtension").contains(ps.get(ps.size() - 1))) {
      Object prof = split(first0(get(type0(e), "profile")), "|").get(0);
      if (!T(prof)) {
        prof = fixedValue(byId.get(sliceId + ".url"));
      }
      if (!T(prof)) {
        prof = e.get("sliceName");
      }
      return eq(get(v, "url"), prof);
    }
    List<Map<String, Object>> disc = maps(get(get(byIdOr(parentId(sliceId)), "slicing", new LinkedHashMap<>()), "discriminator", new ArrayList<>()));
    if (disc.isEmpty()) {
      return false;
    }
    for (Map<String, Object> d : disc) {
      Object dt = d.get("type");
      if (eq(dt, "exists")) {
        List<String> path = discPath(str(d.get("path")));
        Map<String, Object> el = byId.get(sliceId + "." + discRel(sliceId, path));
        boolean present;
        if (!path.isEmpty()) {
          List<String> bare = new ArrayList<>();
          for (String x : path) {
            bare.add(x.replace("[x]", ""));
          }
          present = !at(v, bare).isEmpty();
        } else {
          present = true;
        }
        if (T(el) && ((eq(el.get("max"), "0") && present) || (num(el, "min", 0) >= 1 && !present))) {
          return false;
        }
        continue;
      }
      if (eq(dt, "type") || eq(dt, "profile")) {
        if (!typeMatches(v, sliceId, d)) {
          return false;
        }
        continue;
      }
      if (!eq(dt, "value") && !eq(dt, "pattern")) {
        return false;
      }
      List<String> segs = discPath(str(d.get("path")));
      int cut = segs.contains("resolve()") ? segs.indexOf("resolve()") : segs.size();
      String rel = discRel(sliceId, segs.subList(0, cut));
      Map<String, Object> el;
      if (rel.isEmpty()) {
        el = e;
      } else {
        el = byId.get(sliceId + "." + rel);
        if (!T(el)) {
          el = byId.get(sliceId + "." + rel + "[x]");
        }
        if (!T(el)) {
          el = typeProfileElement(sliceId, rel);
        }
      }
      List<Object> got = listOf(v);
      for (String key : segs) {
        List<Object> nx = new ArrayList<>();
        if (key.equals("resolve()")) {
          for (Object g : got) {
            Map<String, Object> r = resolveRef(g);
            if (T(r)) {
              nx.add(r);
            }
          }
        } else {
          for (Object g : got) {
            if (g instanceof Map) {
              nx.addAll(discStep(M(g), key));
            }
          }
        }
        got = nx;
      }
      if (cut < segs.size()) {
        el = targetElement(el, String.join(".", segs.subList(cut + 1, segs.size())));
      }
      Object want = fixedValue(el);
      // fixed on an ancestor, or on the slices of a sliced element on the way (code.coding:loinc.code)
      List<Object> wants = want != null ? listOf(want) : cut == segs.size() ? discWants(sliceId, rel.isEmpty() ? List.of() : split(rel, ".")) : new ArrayList<>();
      if (segs.size() >= 2 && segs.subList(segs.size() - 2, segs.size()).equals(List.of("meta", "profile")) && cut == segs.size()) {
        // the profile the resource claims, any version, against the fixed one or else the slice's type profile
        String base = rstrip(rel.length() > 12 ? rel.substring(0, rel.length() - 12) : "", ".");
        Map<String, Object> owner = or(!base.isEmpty() ? byId.get(sliceId + "." + base) : e, new LinkedHashMap<>());
        Set<String> urls = new LinkedHashSet<>();
        for (Object w : wants) {
          if (w instanceof String) {
            urls.add(split((String) w, "|").get(0));
          }
        }
        if (urls.isEmpty()) {
          for (Object t : list(owner, "type")) {
            for (Object u : asListOf(get(t, "profile"))) {
              urls.add(split(str(u), "|").get(0));
            }
          }
        }
        if (!urls.isEmpty()) {
          boolean claimed = false;
          for (Object g : got) {
            if (g instanceof String && urls.contains(split((String) g, "|").get(0))) {
              claimed = true;
            }
          }
          if (!claimed) {
            return false;
          }
          continue;
        }
      }
      if (wants.isEmpty()) {
        String vs = split(str(get(or(get(el, "binding"), new LinkedHashMap<>()), "valueSet", "")), "|").get(0);
        if (vs.isEmpty() && segs.equals(List.of("system"))) {
          // a coding slice told apart by its system, with no system of its own: the systems of the value set it binds
          vs = split(str(get(or(e.get("binding"), EMPTY), "valueSet", "")), "|").get(0);
          got = listOf(v);
        }
        if (el != null && (got.isEmpty() && num(el, "min", 0) == 0 || vs.isEmpty())) {
          // the slice leaves this path open
          continue;
        }
        Map<String, Object> exp = new LinkedHashMap<>();
        if (!vs.isEmpty()) {
          exp = b.expansions.get(vs);
          if (!T(exp)) {
            exp = b.packageExpansion(vs);
          }
          exp = or(exp, new LinkedHashMap<>());
        }
        List<Map<String, Object>> contained = flattenContains(get(get(exp, "expansion", new LinkedHashMap<>()), "contains", new ArrayList<>()));
        Set<K> allowed = new HashSet<>();
        Set<Object> allowedCodes = new HashSet<>();
        for (Map<String, Object> c : contained) {
          allowed.add(new K(c.get("system"), c.get("code")));
          allowedCodes.add(c.get("code"));
        }
        boolean partial = contained.isEmpty() || truncated(exp);
        Set<Object> systems = !vs.isEmpty() && partial ? new HashSet<>(b.vsSystems(vs)) : new HashSet<>();
        boolean hit = false;
        for (Map<String, Object> c : codingsIn(got)) {
          if (allowed.contains(new K(c.get("system"), c.get("code")))) {
            hit = true;
            break;
          }
        }
        if (!hit) {
          for (Object g : got) {
            if (g instanceof String && allowedCodes.contains(g)) {
              hit = true;
              break;
            }
          }
        }
        if (!hit) {
          for (Map<String, Object> c : codingsIn(got)) {
            if (systems.contains(c.get("system")) && !claimedElsewhere(sliceId, rel, vs, c)) {
              hit = true;
              break;
            }
          }
        }
        if (!hit) {
          return false;
        }
        continue;
      }
      boolean any = false;
      for (Object g : got) {
        for (Object w : wants) {
          any |= contains(g, w);
        }
      }
      if (!any) {
        return false;
      }
    }
    return true;
  }

  /** The element id path below a slice for discriminator segments: extension('url') becomes the extension:slice with that url. */
  String discRel(String sliceId, List<String> segs) {
    List<String> out = new ArrayList<>();
    String cur = sliceId;
    for (String seg : segs) {
      java.util.regex.Matcher m = re("(\\w+)\\('([^']*)'\\)").matcher(seg);
      if (m.matches()) {
        Map<String, Object> hit = null;
        for (Map<String, Object> c : kidsOf(cur + "." + m.group(1))) {
          Map<String, Object> t = maps(or(c.get("type"), listOf(new LinkedHashMap<>()))).stream().findFirst().orElse(new LinkedHashMap<>());
          String prof = split(first0(or(t.get("profile"), listOf(""))), "|").get(0);
          if (isSlice(id(c)) && (m.group(2).equals(prof) || eq(m.group(2), fixedValue(byId.get(id(c) + ".url"))))) {
            hit = c;
            break;
          }
        }
        seg = hit != null ? rpartition(id(hit), ".")[2] : m.group(1);
      } else if (seg.startsWith("ofType(") && !out.isEmpty()) {
        String t = seg.substring(7, seg.length() - 1);
        String typed = cur + "[x]:" + out.get(out.size() - 1) + upper(head(t, 1)) + from(t, 1);
        if (byId.containsKey(typed) || byId.containsKey(cur + "[x]")) {
          out.set(out.size() - 1, byId.containsKey(typed) ? rpartition(typed, ".")[2] : out.get(out.size() - 1) + "[x]");
          cur = byId.containsKey(typed) ? typed : cur + "[x]";
        }
        continue;
      }
      out.add(seg);
      cur = cur + "." + seg;
    }
    return String.join(".", out);
  }

  /** Values fixed at segs below eid: on the element, from a fixed or pattern ancestor, or any of the slices of a sliced element on the way. */
  List<Object> discWants(String eid, List<String> segs) {
    Map<String, Object> el = byId.get(eid);
    if (el == null) {
      return new ArrayList<>();
    }
    List<Object> vals = fixedValue(el) != null ? listOf(fixedValue(el)) : new ArrayList<>();
    if (!vals.isEmpty()) {
      for (String seg : segs) {
        List<Object> nx = new ArrayList<>();
        for (Object y : vals) {
          if (y instanceof Map) {
            nx.addAll(asList(choice(M(y), seg)));
          }
        }
        vals = nx;
      }
    }
    if (!vals.isEmpty() || segs.isEmpty()) {
      return vals;
    }
    Map<String, Object> nxt = byId.get(eid + "." + segs.get(0));
    if (!T(nxt)) {
      nxt = byId.get(eid + "." + segs.get(0) + "[x]");
    }
    if (nxt == null) {
      return new ArrayList<>();
    }
    List<Object> out = discWants(id(nxt), segs.subList(1, segs.size()));
    if (!out.isEmpty()) {
      return out;
    }
    for (Map<String, Object> c : kidsOf(id(nxt))) {
      if (isSlice(id(c)) && !eq(c.get("max"), "0")) {
        out.addAll(discWants(id(c), segs.subList(1, segs.size())));
      }
    }
    return out;
  }

  /** A coding that another slice's value set could also hold, when slices are told apart by value sets that cannot be listed. */
  boolean claimedElsewhere(String sliceId, String rel, String vs, Map<String, Object> c) {
    for (Map<String, Object> s : kidsOf(parentId(sliceId))) {
      if (!isSlice(id(s)) || id(s).equals(sliceId) || eq(s.get("max"), "0")) {
        continue;
      }
      Map<String, Object> el = s;
      if (!rel.isEmpty()) {
        el = byId.get(id(s) + "." + rel);
        if (!T(el)) {
          el = byId.get(id(s) + "." + rel + "[x]");
        }
      }
      String other = split(str(or(get(or(get(el, "binding"), new LinkedHashMap<>()), "valueSet"), "")), "|").get(0);
      if (other.isEmpty() || other.equals(vs)) {
        continue;
      }
      Map<String, Object> exp = b.expansions.get(other);
      if (!T(exp)) {
        exp = b.packageExpansion(other);
      }
      exp = or(exp, new LinkedHashMap<>());
      List<Map<String, Object>> contained = flattenContains(get(get(exp, "expansion", new LinkedHashMap<>()), "contains", new ArrayList<>()));
      for (Map<String, Object> x : contained) {
        if (eq(x.get("system"), c.get("system")) && eq(x.get("code"), c.get("code"))) {
          return true;
        }
      }
      if ((contained.isEmpty() || truncated(exp)) && b.vsSystems(other).contains(c.get("system"))) {
        return true;
      }
    }
    return false;
  }

  /** The element at rel in the first target profile of a reference element that fixes or binds it. */
  Map<String, Object> targetElement(Map<String, Object> refEl, String rel) {
    for (Map<String, Object> t : maps(refEl, "type")) {
      for (Object u : list(t, "targetProfile")) {
        Map<String, Object> tsd = or(b.sdByUrl(split(str(u), "|").get(0)), new LinkedHashMap<>());
        Set<String> ids = Set.of(str(tsd.get("type")) + "." + rel, str(tsd.get("type")) + "." + rel + "[x]");
        for (Map<String, Object> x : elements(tsd, "snapshot")) {
          if (ids.contains(x.get("id"))) {
            if (fixedValue(x) != null || eq(get(or(x.get("binding"), new LinkedHashMap<>()), "strength"), "required")) {
              return x;
            }
            break;
          }
        }
      }
    }
    return null;
  }

  record SliceKinds(Set<Object> types, Set<String> profiles, List<String> segs, Set<String> unloaded) {
  }

  /**
   * Resource or data types and profiles a type/profile discriminator asks of a slice, unloaded being its profiles when
   * none of them can be read
   */
  SliceKinds sliceKinds(String sliceId, Map<String, Object> d) {
    List<String> segs = discPath(str(d.get("path")).replace("[x]", ""));
    List<String> rs = new ArrayList<>();
    for (String x : segs) {
      if (!x.equals("resolve()")) {
        rs.add(x);
      }
    }
    String rel = discRel(sliceId, rs);
    Map<String, Object> el;
    if (rel.isEmpty()) {
      el = byId.get(sliceId);
    } else {
      el = byId.get(sliceId + "." + rel);
      if (!T(el)) {
        el = byId.get(sliceId + "." + rel + "[x]");
      }
    }
    List<Map<String, Object>> kinds = maps(el, "type");
    if (eq(d.get("type"), "profile") && !rel.isEmpty() && kinds.stream().noneMatch(t -> T(t.get("profile"))) && !segs.contains("resolve()")
        && maps(byIdOr(sliceId), "type").stream().anyMatch(t -> T(t.get("profile")))) {
      // a profile asked of a primitive part (identifier.system) is the datatype profile of the slice itself
      kinds = maps(byId.get(sliceId), "type");
    }
    if (!kinds.isEmpty() && !segs.contains("resolve()") && kinds.stream().allMatch(t -> eq(t.get("code"), "Reference"))) {
      // a type or profile asked of a Reference is asked of what it points to
      segs = new ArrayList<>(segs);
      segs.add("resolve()");
    }
    List<String> urls = new ArrayList<>();
    Set<Object> types = new LinkedHashSet<>();
    if (segs.contains("resolve()")) {
      for (Map<String, Object> t : kinds) {
        for (Object u : list(t, "targetProfile")) {
          urls.add(split(str(u), "|").get(0));
        }
      }
      for (String u : urls) {
        Object ty = get(or(b.sdByUrl(u), new LinkedHashMap<>()), "type");
        if (!T(ty)) {
          List<String> us = split(rstrip(u, "/"), "/");
          ty = us.get(us.size() - 1);
        }
        types.add(ty);
      }
    } else {
      for (Map<String, Object> t : kinds) {
        for (Object u : list(t, "profile")) {
          urls.add(split(str(u), "|").get(0));
        }
        types.add(t.get("code"));
      }
      if (types.contains("Resource") || types.contains("DomainResource")) {
        // any resource, as its profiles constrain it (a Bundle entry's resource)
        for (String u : urls) {
          Object ty = get(b.sdByUrl(u), "type");
          if (ty != null) {
            types.add(ty);
          }
        }
      }
    }
    Set<String> profiles = new LinkedHashSet<>();
    boolean loaded = false;
    for (String u : urls) {
      if (eq(get(or(b.sdByUrl(u), new LinkedHashMap<>()), "derivation"), "constraint")) {
        profiles.add(u);
      }
      loaded |= T(b.sdByUrl(u));
    }
    return new SliceKinds(types, profiles, segs, !urls.isEmpty() && !loaded ? new HashSet<>(urls) : new HashSet<>());
  }

  /** (path, value) of every fixed or pattern element a profile requires, at any depth. */
  List<Object[]> requiredFixed(String url) {
    Object hit = b.reqfixedCache.get(url);
    if (hit == null) {
      List<Map<String, Object>> rels = elements(b.sdByUrl(url), "snapshot");
      Map<Object, Object> mins = new HashMap<>();
      for (Map<String, Object> x : rels) {
        mins.put(x.get("id"), get(x, "min", 0L));
      }
      List<Object[]> out = new ArrayList<>();
      for (Map<String, Object> x : rels) {
        List<String> parts = split(str(x.get("id")), ".");
        if (parts.size() <= 1 || fixedValue(x) == null) {
          continue;
        }
        boolean all = true;
        for (int i = 2; i <= parts.size(); i++) {
          String k = String.join(".", parts.subList(0, i));
          if (num(mins.containsKey(k) ? mins.get(k) : 1L) < 1) {
            all = false;
            break;
          }
        }
        if (all) {
          List<String> p = split(str(x.get("path")).replace("[x]", ""), ".");
          out.add(new Object[] {new ArrayList<>(p.subList(1, p.size())), fixedValue(x)});
        }
      }
      hit = out;
      b.reqfixedCache.put(url, hit);
    }
    return (List<Object[]>) hit;
  }

  static List<Object> at(Object g, List<String> path) {
    List<Object> vals = listOf(g);
    for (String seg : path) {
      List<Object> nx = new ArrayList<>();
      for (Object y : vals) {
        if (y instanceof Map) {
          nx.addAll(asListOf(choice(M(y), seg)));
        }
      }
      vals = nx;
    }
    return vals;
  }

  private boolean carries(Object g, List<Object[]> fixed) {
    for (Object[] pw : fixed) {
      boolean any = false;
      for (Object y : at(g, (List<String>) pw[0])) {
        if (contains(y, pw[1])) {
          any = true;
          break;
        }
      }
      if (!any) {
        return false;
      }
    }
    return true;
  }

  boolean conforms(Object g, String url) {
    List<Object[]> fixed = requiredFixed(url);
    return !fixed.isEmpty() && carries(g, fixed);
  }

  /** A profile and the constraint profiles it derives from. */
  List<String> lineage(String url) {
    List<String> out = new ArrayList<>();
    while (T(url) && !out.contains(url) && out.size() < 20) {
      Map<String, Object> s = b.sdByUrl(url);
      if (!T(s) || !eq(s.get("derivation"), "constraint")) {
        break;
      }
      out.add(url);
      url = split(str(or(s.get("baseDefinition"), "")), "|").get(0);
    }
    return out;
  }

  /** A type or profile discriminator: the resource or choice type, or the profile the value claims or whose required fixed parts it carries. */
  boolean typeMatches(Object v, String sliceId, Map<String, Object> d) {
    SliceKinds sk = sliceKinds(sliceId, d);
    List<Object> parents = listOf(v);
    List<Object> got = listOf(v);
    for (String key : sk.segs()) {
      parents = got;
      List<Object> nx = new ArrayList<>();
      if (key.equals("resolve()")) {
        for (Object g : got) {
          Map<String, Object> r = resolveRef(g);
          if (T(r)) {
            nx.add(r);
          }
        }
      } else {
        for (Object g : got) {
          if (g instanceof Map) {
            nx.addAll(discStep(M(g), key));
          }
        }
      }
      got = nx;
    }
    List<String> sg = sk.segs();
    if (!sg.isEmpty() && sg.get(sg.size() - 1).equals("resolve()") && got.isEmpty()) {
      // a record outside the package: take it by the type its reference names, when no other slice could hold that type
      Set<Object> named = new HashSet<>();
      for (Object p : parents) {
        if (p instanceof Map) {
          String text = get(p, "type") instanceof String ? (String) get(p, "type") : str(or(get(p, "reference"), ""));
          Matcher m = re("(?:^|/)([A-Z][A-Za-z]+)/[^/]+$").matcher(text);
          if (m.find()) {
            named.add(m.group(1));
          }
        }
      }
      if (!named.stream().anyMatch(sk.types()::contains)) {
        return false;
      }
      for (Map<String, Object> c : kids.getOrDefault(parentId(sliceId), List.of())) {
        if (isSlice(id(c)) && !id(c).equals(sliceId) && named.stream().anyMatch(sliceKinds(id(c), d).types()::contains)) {
          return false;
        }
      }
      return true;
    }
    List<Map<String, Object>> res = new ArrayList<>();
    for (Object g : got) {
      if (g instanceof Map && has(g, "resourceType")) {
        res.add(M(g));
      }
    }
    if (res.isEmpty() && eq(d.get("type"), "profile")) {
      // a profile discriminator on a primitive part (identifier.system) means the datatype profile of the whole value
      List<Object> pool = new ArrayList<>();
      for (Object g : got) {
        if (g instanceof Map) {
          pool.add(g);
        }
      }
      if (pool.isEmpty() && !got.isEmpty()) {
        pool.add(v);
      }
      for (Object g : pool) {
        for (String u : sk.profiles()) {
          if (conforms(g, u)) {
            return true;
          }
        }
      }
      return false;
    }
    if (res.isEmpty()) {
      if (sk.segs().isEmpty()) {
        return false;
      }
      String lastSeg = sk.segs().get(sk.segs().size() - 1);
      for (Object p : parents) {
        if (!(p instanceof Map)) {
          continue;
        }
        for (Object c : sk.types()) {
          if (T(c) && M(p).containsKey(lastSeg + upper(head(str(c), 1)) + from(str(c), 1))) {
            return true;
          }
        }
      }
      return false;
    }
    List<Map<String, Object>> typed = new ArrayList<>();
    for (Map<String, Object> g : res) {
      if (sk.types().contains(g.get("resourceType"))) {
        typed.add(g);
      }
    }
    if (eq(d.get("type"), "profile") && !sk.unloaded().isEmpty()) {
      for (Map<String, Object> g : typed) {
        for (Object u : asList(get(or(g.get("meta"), new LinkedHashMap<>()), "profile"))) {
          if (sk.unloaded().contains(split(str(u), "|").get(0))) {
            return true;
          }
        }
      }
      return false;
    }
    if (eq(d.get("type"), "type") || sk.profiles().isEmpty()) {
      return !typed.isEmpty();
    }
    for (Map<String, Object> g : typed) {
      Set<String> claimed = new LinkedHashSet<>();
      for (Object u : asListOf(get(or(g.get("meta"), new LinkedHashMap<>()), "profile"))) {
        claimed.add(split(str(u), "|").get(0));
      }
      if (!claimed.isEmpty()) {
        for (String u : claimed) {
          for (String l : lineage(u)) {
            if (sk.profiles().contains(l)) {
              return true;
            }
          }
        }
        for (String u : sk.profiles()) {
          boolean shared = false;
          for (String l : lineage(u)) {
            if (claimed.contains(l)) {
              shared = true;
              break;
            }
          }
          if (shared && carries(g, requiredFixed(u))) {
            return true;
          }
        }
        continue;
      }
      for (String u : sk.profiles()) {
        if (conforms(g, u)) {
          return true;
        }
      }
      // nothing to check against: take it only when no other slice could hold this resource type
      boolean held = false;
      for (Map<String, Object> c : kidsOf(parentId(sliceId))) {
        if (isSlice(id(c)) && !id(c).equals(sliceId) && sliceKinds(id(c), d).types().contains(g.get("resourceType"))) {
          held = true;
          break;
        }
      }
      if (!held) {
        boolean anyFixed = false;
        for (String u : sk.profiles()) {
          if (!requiredFixed(u).isEmpty()) {
            anyFixed = true;
            break;
          }
        }
        if (!anyFixed) {
          return true;
        }
      }
    }
    return false;
  }

  Map<String, Object> resolveRef(Object g) {
    Object ref = g instanceof Map ? get(g, "reference") : null;
    if (!(ref instanceof String)) {
      return null;
    }
    String r = (String) ref;
    if (r.startsWith("#")) {
      for (Object c : asListOf(get(example, "contained"))) {
        if (c instanceof Map && eq(get(c, "id"), r.substring(1))) {
          return M(c);
        }
      }
      return null;
    }
    return b.findInstance(r, example);
  }
}
