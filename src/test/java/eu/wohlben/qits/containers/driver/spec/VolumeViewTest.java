package eu.wohlben.qits.containers.driver.spec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** qits-3545: a read-only view of one directory of a volume, and its {@code --mount} value. */
public class VolumeViewTest {

  @Test
  public void spellsEachCombinationOfTheTwoOptions() {
    assertEquals(
        "type=volume,source=qits_git,target=/mirror",
        new VolumeView("qits_git", "", "/mirror", false).spelling());
    assertEquals(
        "type=volume,source=qits_git,target=/mirror,readonly",
        VolumeView.readOnly("qits_git", "/mirror").spelling());
    assertEquals(
        "type=volume,source=qits_git,target=/mirror,volume-subpath=repos/a.git/objects",
        new VolumeView("qits_git", "repos/a.git/objects", "/mirror", false).spelling());
    assertEquals(
        "type=volume,source=qits_git,target=/mirror,readonly,volume-subpath=repos/a.git/objects",
        VolumeView.readOnly("qits_git", "repos/a.git/objects", "/mirror").spelling());
  }

  @Test
  public void aNullOrEmptySubpathIsTheWholeVolume() {
    assertEquals("", new VolumeView("v", null, "/m", true).subpath());
    assertEquals("", new VolumeView("v", "", "/m", true).subpath());
  }

  @Test
  public void acceptsDotNamesInsideASegment() {
    assertEquals(".git/objects", VolumeView.readOnly("v", ".git/objects", "/m").subpath());
    assertEquals("a..b", VolumeView.readOnly("v", "a..b", "/m").subpath());
  }

  @Test
  public void refusesASubpathThatLeavesTheVolumeOrForgesAField() {
    for (String bad :
        new String[] {
          "/abs", "a/", "a//b", "..", "a/../b", ".", "./a", "a/.", "a,readonly=false", "a\"b",
          "a b", "a\nb", "a:b", "a=b", "x".repeat(ContainersIdentifiers.NAME_MAX * 2 + 1)
        }) {
      IllegalArgumentException refused =
          assertThrows(
              IllegalArgumentException.class, () -> VolumeView.readOnly("v", bad, "/m"), bad);
      assertTrue(refused.getMessage().startsWith("Invalid volume subpath: "), refused.getMessage());
    }
    assertThrows(
        IllegalArgumentException.class, () -> ContainersIdentifiers.requireVolumeSubpath(null));
  }

  @Test
  public void refusesATargetOrVolumeThatForgesAField() {
    for (String bad : new String[] {"relative", "/a,readonly=false", "/a\"b", "/a:b", "/a\nb"}) {
      IllegalArgumentException refused =
          assertThrows(IllegalArgumentException.class, () -> VolumeView.readOnly("v", bad), bad);
      assertTrue(refused.getMessage().startsWith("Invalid container path: "), refused.getMessage());
    }
    assertThrows(IllegalArgumentException.class, () -> VolumeView.readOnly("v", null));
    for (String bad : new String[] {"a,b", "/host", "a/b", "", "-a"}) {
      assertThrows(
          IllegalArgumentException.class, () -> VolumeView.readOnly(bad, "/m"), "volume " + bad);
    }
    assertThrows(IllegalArgumentException.class, () -> VolumeView.readOnly(null, "/m"));
  }
}
