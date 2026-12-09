package eu.wohlben.qits.containers.driver.spec;

/**
 * A named volume mounted with options a {@link ContainerSpec.VolumeMount} cannot carry: read-only,
 * one directory of the volume, or both (qits-3545). The system runner mounts one repository of the
 * node git mirror read-only into a release lease this way.
 *
 * <p><b>Not part of {@link ContainerSpec}</b>, because that record is frozen (CS's {@code
 * spec_hash}). The caller passes views beside the spec to {@code DockerArgv.run} or {@code
 * DockerArgv.create}. Like a {@link ContainerSpec.SharedMount}, the volume is not the workload's
 * own, and nothing here removes it.
 *
 * <p>A {@code subpath} needs Docker Engine 26.0 (API 1.45) or newer. {@code readonly} works on
 * every version.
 *
 * @param volumeName the volume, belted by {@link ContainersIdentifiers#requireVolumeName}.
 * @param subpath a directory inside the volume, or empty for the whole volume. Belted by {@link
 *     ContainersIdentifiers#requireVolumeSubpath}. Docker refuses a directory that does not exist.
 * @param containerPath where it lands, belted by {@link ContainersIdentifiers#requireMountTarget}.
 * @param readOnly whether the container may write to it.
 */
public record VolumeView(String volumeName, String subpath, String containerPath, boolean readOnly) {

  public VolumeView {
    ContainersIdentifiers.requireVolumeName(volumeName);
    subpath = subpath == null || subpath.isEmpty() ? "" : subpath;
    if (!subpath.isEmpty()) {
      ContainersIdentifiers.requireVolumeSubpath(subpath);
    }
    ContainersIdentifiers.requireMountTarget(containerPath);
  }

  /** The whole volume, read-only. */
  public static VolumeView readOnly(String volumeName, String containerPath) {
    return new VolumeView(volumeName, "", containerPath, true);
  }

  /** One directory of the volume, read-only. */
  public static VolumeView readOnly(String volumeName, String subpath, String containerPath) {
    return new VolumeView(volumeName, subpath, containerPath, true);
  }

  /**
   * The {@code --mount} value: {@code type=volume,source=<v>,target=<p>[,readonly][,volume-subpath=<s>]}.
   */
  public String spelling() {
    return "type=volume,source="
        + volumeName
        + ",target="
        + containerPath
        + (readOnly ? ",readonly" : "")
        + (subpath.isEmpty() ? "" : ",volume-subpath=" + subpath);
  }
}
