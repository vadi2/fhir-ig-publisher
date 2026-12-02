package org.hl7.fhir.igtools.publisher.clinicalviews;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.hl7.fhir.exceptions.FHIRException;
import org.hl7.fhir.utilities.json.model.JsonObject;
import org.hl7.fhir.utilities.json.parser.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The expected files are the output of the generate.py reference implementation (https://github.com/vadi2/fhir-clinical-views) on the same fixture. */
class ClinicalViewsTest {

  @TempDir
  Path packages;

  @ParameterizedTest
  @ValueSource(strings = {"auto", "views"})
  void matchesTheReferenceImplementation(String mode) throws IOException, URISyntaxException {
    Path dir = Path.of(getClass().getResource("/clinicalviews").toURI());
    Path ig = dir.resolve("ig");
    JsonObject manifest = JsonParser.parseObject(Files.readString(ig.resolve("package.manifest.json")));
    JsonObject expansions = JsonParser.parseObject(Files.readString(ig.resolve("expansions.json")));
    JsonObject config = mode.equals("views") ? JsonParser.parseObject(Files.readString(dir.resolve("views.json"))) : null;

    ClinicalViews cv = new ClinicalViews(ig.toFile(), List.<File>of(packages.toFile()), manifest, expansions);
    JsonObject data = cv.build(config);

    JsonObject expected = JsonParser.parseObject(Files.readString(dir.resolve("expected-" + mode + ".json"), StandardCharsets.UTF_8));
    assertEquals(canonical(expected), canonical(data));
    List<String> warnings = new ArrayList<>();
    for (String w : cv.warnings()) {
      warnings.add(w.replace(packages.toString(), "<packages>"));
    }
    assertEquals(Files.readAllLines(dir.resolve("expected-" + mode + "-warnings.txt"), StandardCharsets.UTF_8), warnings);
  }

  // Translation extensions on the fixture's heart rate profile replace its title, labels and descriptions
  @Test
  void buildsTheViewsInAnotherLanguage() throws IOException, URISyntaxException {
    Path dir = Path.of(getClass().getResource("/clinicalviews").toURI());
    Path ig = dir.resolve("ig");
    JsonObject manifest = JsonParser.parseObject(Files.readString(ig.resolve("package.manifest.json")));
    JsonObject expansions = JsonParser.parseObject(Files.readString(ig.resolve("expansions.json")));

    ClinicalViews cv = new ClinicalViews(ig.toFile(), List.<File>of(packages.toFile()), manifest, expansions);
    JsonObject data = cv.build(null, List.of("en", "sv"), "sv");

    JsonObject expected = JsonParser.parseObject(Files.readString(dir.resolve("expected-auto-sv.json"), StandardCharsets.UTF_8));
    assertEquals(canonical(expected), canonical(data));
    List<String> warnings = new ArrayList<>();
    for (String w : cv.warnings()) {
      warnings.add(w.replace(packages.toString(), "<packages>"));
    }
    assertEquals(Files.readAllLines(dir.resolve("expected-auto-sv-warnings.txt"), StandardCharsets.UTF_8), warnings);
    assertEquals("en", cv.build(null).getJsonObject("meta").asString("lang"));
  }

  // "1.x" picks 1.10.0, the missing 4.0.1 core falls back to 4.0.10, and filter-based value sets are expanded
  @Test
  void matchesTheReferenceImplementationWithDependencyPackages() throws IOException, URISyntaxException {
    Path dir = Path.of(getClass().getResource("/clinicalviews/us-core").toURI());
    Path ig = dir.resolve("ig");
    Path cache = dir.resolve("packages");
    JsonObject manifest = JsonParser.parseObject(Files.readString(ig.resolve("package.manifest.json")));
    JsonObject expansions = JsonParser.parseObject(Files.readString(ig.resolve("expansions.json")));
    JsonObject config = JsonParser.parseObject(Files.readString(dir.resolve("views.json")));

    ClinicalViews cv = new ClinicalViews(ig.toFile(), List.<File>of(cache.toFile()), manifest, expansions);
    JsonObject data = cv.build(config);

    JsonObject expected = JsonParser.parseObject(Files.readString(dir.resolve("expected-views.json"), StandardCharsets.UTF_8));
    assertEquals(canonical(expected), canonical(data));
    List<String> warnings = new ArrayList<>();
    for (String w : cv.warnings()) {
      warnings.add(w.replace(cache.toString(), "<packages>"));
    }
    assertEquals(Files.readAllLines(dir.resolve("expected-views-warnings.txt"), StandardCharsets.UTF_8), warnings);
  }

  @Test
  void curatedViewIsShownOnItsProfilesPage() throws Exception {
    Map<String, String> files = ClinicalViews.siteFiles(build("{\"views\":[{\"id\":\"hr\",\"profile\":\"west-a-heart-rate\"},"
      + "{\"id\":\"flow\",\"kind\":\"use-case\",\"profile\":\"west-a-consciousness\"}]}"));
    JsonObject site = JsonParser.parseObject(files.get("_data/clinicalviews.json"));
    assertEquals("hr", site.getJsonObject("profiles").asString("west-a-heart-rate"));
    assertEquals("west-a-consciousness", site.getJsonObject("profiles").asString("west-a-consciousness"));
    assertFalse(site.has("views"));
    assertTrue(files.containsKey("clinical-views-data/hr.js"));
    assertTrue(files.containsKey("clinical-views-data/west-a-consciousness.js"));
    assertFalse(files.containsKey("clinical-views-data/west-a-heart-rate.js"));
    assertFalse(files.containsKey("clinical-views-data/flow.js"));
    assertFalse(files.containsKey("clinical-views-data/all.js"));
  }

  @Test
  void dataCannotEndItsScriptTag() throws Exception {
    JsonObject data = build(null);
    data.getJsonObjects("models").get(0).set("title", "</script><script>alert(1)</script>");
    for (String js : ClinicalViews.siteFiles(data).values()) {
      assertFalse(js.contains("</script"));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "{\"views\":[{\"profile\":\"west-a-heart-rate\"}]}",
    "{\"views\":[{\"id\":\"x\\\"><img src=x onerror=alert(1)>\",\"profile\":\"west-a-heart-rate\"}]}",
    "{\"views\":[{\"id\":\"../x\",\"profile\":\"west-a-heart-rate\"}]}",
    "{\"views\":[{\"id\":\"hr\",\"profile\":\"west-a-heart-rate\"},{\"id\":\"hr\",\"profile\":\"west-a-consciousness\"}]}",
    "{\"views\":[{\"id\":\"hr\"}]}"})
  void rejectsAViewItCannotName(String config) {
    FHIRException e = assertThrows(FHIRException.class, () -> build(config));
    assertTrue(e.getMessage().startsWith("The clinical view "), e.getMessage());
  }

  @Test
  void warnsWhenThereIsNothingToShow(@TempDir Path empty) {
    ClinicalViews cv = new ClinicalViews(empty.toFile(), List.<File>of(packages.toFile()), null, null);
    assertEquals(0, cv.build(null).getJsonArray("models").size());
    assertTrue(cv.warnings().stream().anyMatch(w -> w.startsWith("No StructureDefinition-*.json")), cv.warnings().toString());
  }

  private JsonObject build(String config) throws IOException, URISyntaxException {
    Path ig = Path.of(getClass().getResource("/clinicalviews/ig").toURI());
    JsonObject expansions = JsonParser.parseObject(Files.readString(ig.resolve("expansions.json")));
    return new ClinicalViews(ig.toFile(), List.<File>of(packages.toFile()), null, expansions).build(config == null ? null : JsonParser.parseObject(config));
  }

  /** Sorted keys and integral numbers as integers, since Python writes 3.0 where Java may write 3. */
  private static String canonical(JsonObject o) {
    return JsonParser.compose(Py.toJson(sorted(Py.fromJson(o))), true);
  }

  private static Object sorted(Object o) {
    if (o instanceof Map) {
      Map<String, Object> out = new TreeMap<>();
      for (Map.Entry<String, Object> e : Py.M(o).entrySet()) {
        out.put(e.getKey(), sorted(e.getValue()));
      }
      return new java.util.LinkedHashMap<>(out);
    }
    if (o instanceof List) {
      List<Object> out = new ArrayList<>();
      for (Object x : Py.L(o)) {
        out.add(sorted(x));
      }
      return out;
    }
    if (o instanceof Double && ((Double) o) == Math.rint((Double) o) && !((Double) o).isInfinite()) {
      return (long) (double) (Double) o;
    }
    return o;
  }
}
