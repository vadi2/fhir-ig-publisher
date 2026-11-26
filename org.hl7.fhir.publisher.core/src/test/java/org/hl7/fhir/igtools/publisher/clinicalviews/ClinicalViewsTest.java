package org.hl7.fhir.igtools.publisher.clinicalviews;

import static org.junit.jupiter.api.Assertions.assertEquals;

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

import org.hl7.fhir.utilities.json.model.JsonObject;
import org.hl7.fhir.utilities.json.parser.JsonParser;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The expected files are the output of the scripts/clinical-views/generate.py reference implementation on the same fixture. */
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
