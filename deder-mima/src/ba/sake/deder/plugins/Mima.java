package ba.sake.deder.plugins;

import ba.sake.deder.config.DederPlugins;
import java.lang.Boolean;
import java.lang.Object;
import java.lang.Override;
import java.lang.String;
import java.lang.StringBuilder;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.pkl.config.java.mapper.Named;

public final class Mima {
  public final @NonNull MimaPluginConfig config;

  public Mima(@Named("config") @NonNull MimaPluginConfig config) {
    this.config = config;
  }

  public Mima withConfig(@NonNull MimaPluginConfig config) {
    return new Mima(config);
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj) return true;
    if (obj == null) return false;
    if (this.getClass() != obj.getClass()) return false;
    Mima other = (Mima) obj;
    if (!Objects.equals(this.config, other.config)) return false;
    return true;
  }

  @Override
  public int hashCode() {
    int result = 1;
    result = 31 * result + Objects.hashCode(this.config);
    return result;
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder(100);
    builder.append(Mima.class.getSimpleName()).append(" {");
    appendProperty(builder, "config", this.config);
    builder.append("\n}");
    return builder.toString();
  }

  private static void appendProperty(StringBuilder builder, String name, Object value) {
    builder.append("\n  ").append(name).append(" = ");
    String[] lines = Objects.toString(value).split("\n");
    builder.append(lines[0]);
    for (int i = 1; i < lines.length; i++) {
      builder.append("\n  ").append(lines[i]);
    }
  }

  public static final class MimaPlugin extends DederPlugins.DederPlugin {
    public final @NonNull String version;

    public final @NonNull MimaPluginConfig config;

    public MimaPlugin(@Named("id") @NonNull String id,
        @Named("deps") @NonNull List<@NonNull String> deps,
        @Named("version") @NonNull String version,
        @Named("config") @NonNull MimaPluginConfig config) {
      super(id, deps);
      this.version = version;
      this.config = config;
    }

    public MimaPlugin withId(@NonNull String id) {
      return new MimaPlugin(id, deps, version, config);
    }

    public MimaPlugin withDeps(@NonNull List<@NonNull String> deps) {
      return new MimaPlugin(id, deps, version, config);
    }

    public MimaPlugin withVersion(@NonNull String version) {
      return new MimaPlugin(id, deps, version, config);
    }

    public MimaPlugin withConfig(@NonNull MimaPluginConfig config) {
      return new MimaPlugin(id, deps, version, config);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      MimaPlugin other = (MimaPlugin) obj;
      if (!Objects.equals(this.id, other.id)) return false;
      if (!Objects.equals(this.deps, other.deps)) return false;
      if (!Objects.equals(this.version, other.version)) return false;
      if (!Objects.equals(this.config, other.config)) return false;
      return true;
    }

    @Override
    public int hashCode() {
      int result = 1;
      result = 31 * result + Objects.hashCode(this.id);
      result = 31 * result + Objects.hashCode(this.deps);
      result = 31 * result + Objects.hashCode(this.version);
      result = 31 * result + Objects.hashCode(this.config);
      return result;
    }

    @Override
    public String toString() {
      StringBuilder builder = new StringBuilder(250);
      builder.append(MimaPlugin.class.getSimpleName()).append(" {");
      appendProperty(builder, "id", this.id);
      appendProperty(builder, "deps", this.deps);
      appendProperty(builder, "version", this.version);
      appendProperty(builder, "config", this.config);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public static final class MimaPluginConfig {
    public final @NonNull ModuleDefaults defaults;

    public final @NonNull Map<@NonNull String, @NonNull ModuleOverride> modules;

    public MimaPluginConfig(@Named("defaults") @NonNull ModuleDefaults defaults,
        @Named("modules") @NonNull Map<@NonNull String, @NonNull ModuleOverride> modules) {
      this.defaults = defaults;
      this.modules = modules;
    }

    public MimaPluginConfig withDefaults(@NonNull ModuleDefaults defaults) {
      return new MimaPluginConfig(defaults, modules);
    }

    public MimaPluginConfig withModules(
        @NonNull Map<@NonNull String, @NonNull ModuleOverride> modules) {
      return new MimaPluginConfig(defaults, modules);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      MimaPluginConfig other = (MimaPluginConfig) obj;
      if (!Objects.equals(this.defaults, other.defaults)) return false;
      if (!Objects.equals(this.modules, other.modules)) return false;
      return true;
    }

    @Override
    public int hashCode() {
      int result = 1;
      result = 31 * result + Objects.hashCode(this.defaults);
      result = 31 * result + Objects.hashCode(this.modules);
      return result;
    }

    @Override
    public String toString() {
      StringBuilder builder = new StringBuilder(150);
      builder.append(MimaPluginConfig.class.getSimpleName()).append(" {");
      appendProperty(builder, "defaults", this.defaults);
      appendProperty(builder, "modules", this.modules);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public static final class ProblemFilter {
    public final @NonNull String problem;

    public final @NonNull String name;

    public ProblemFilter(@Named("problem") @NonNull String problem,
        @Named("name") @NonNull String name) {
      this.problem = problem;
      this.name = name;
    }

    public ProblemFilter withProblem(@NonNull String problem) {
      return new ProblemFilter(problem, name);
    }

    public ProblemFilter withName(@NonNull String name) {
      return new ProblemFilter(problem, name);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      ProblemFilter other = (ProblemFilter) obj;
      if (!Objects.equals(this.problem, other.problem)) return false;
      if (!Objects.equals(this.name, other.name)) return false;
      return true;
    }

    @Override
    public int hashCode() {
      int result = 1;
      result = 31 * result + Objects.hashCode(this.problem);
      result = 31 * result + Objects.hashCode(this.name);
      return result;
    }

    @Override
    public String toString() {
      StringBuilder builder = new StringBuilder(150);
      builder.append(ProblemFilter.class.getSimpleName()).append(" {");
      appendProperty(builder, "problem", this.problem);
      appendProperty(builder, "name", this.name);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public static final class ModuleDefaults {
    public final boolean enabled;

    public final @NonNull List<@NonNull String> previousVersions;

    public final @NonNull List<@NonNull String> previousArtifacts;

    public final @NonNull CheckDirection checkDirection;

    public final @NonNull List<@NonNull ProblemFilter> binaryIssueFilters;

    public final @NonNull Map<@NonNull String, @NonNull List<@NonNull ProblemFilter>> backwardIssueFilters;

    public final @NonNull Map<@NonNull String, @NonNull List<@NonNull ProblemFilter>> forwardIssueFilters;

    public final @NonNull List<@NonNull String> excludeAnnotations;

    public final boolean reportSignatureProblems;

    public ModuleDefaults(@Named("enabled") boolean enabled,
        @Named("previousVersions") @NonNull List<@NonNull String> previousVersions,
        @Named("previousArtifacts") @NonNull List<@NonNull String> previousArtifacts,
        @Named("checkDirection") @NonNull CheckDirection checkDirection,
        @Named("binaryIssueFilters") @NonNull List<@NonNull ProblemFilter> binaryIssueFilters,
        @Named("backwardIssueFilters") @NonNull Map<@NonNull String, @NonNull List<@NonNull ProblemFilter>> backwardIssueFilters,
        @Named("forwardIssueFilters") @NonNull Map<@NonNull String, @NonNull List<@NonNull ProblemFilter>> forwardIssueFilters,
        @Named("excludeAnnotations") @NonNull List<@NonNull String> excludeAnnotations,
        @Named("reportSignatureProblems") boolean reportSignatureProblems) {
      this.enabled = enabled;
      this.previousVersions = previousVersions;
      this.previousArtifacts = previousArtifacts;
      this.checkDirection = checkDirection;
      this.binaryIssueFilters = binaryIssueFilters;
      this.backwardIssueFilters = backwardIssueFilters;
      this.forwardIssueFilters = forwardIssueFilters;
      this.excludeAnnotations = excludeAnnotations;
      this.reportSignatureProblems = reportSignatureProblems;
    }

    public ModuleDefaults withEnabled(boolean enabled) {
      return new ModuleDefaults(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleDefaults withPreviousVersions(@NonNull List<@NonNull String> previousVersions) {
      return new ModuleDefaults(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleDefaults withPreviousArtifacts(@NonNull List<@NonNull String> previousArtifacts) {
      return new ModuleDefaults(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleDefaults withCheckDirection(@NonNull CheckDirection checkDirection) {
      return new ModuleDefaults(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleDefaults withBinaryIssueFilters(
        @NonNull List<@NonNull ProblemFilter> binaryIssueFilters) {
      return new ModuleDefaults(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleDefaults withBackwardIssueFilters(
        @NonNull Map<@NonNull String, @NonNull List<@NonNull ProblemFilter>> backwardIssueFilters) {
      return new ModuleDefaults(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleDefaults withForwardIssueFilters(
        @NonNull Map<@NonNull String, @NonNull List<@NonNull ProblemFilter>> forwardIssueFilters) {
      return new ModuleDefaults(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleDefaults withExcludeAnnotations(
        @NonNull List<@NonNull String> excludeAnnotations) {
      return new ModuleDefaults(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleDefaults withReportSignatureProblems(boolean reportSignatureProblems) {
      return new ModuleDefaults(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      ModuleDefaults other = (ModuleDefaults) obj;
      if (!Objects.equals(this.enabled, other.enabled)) return false;
      if (!Objects.equals(this.previousVersions, other.previousVersions)) return false;
      if (!Objects.equals(this.previousArtifacts, other.previousArtifacts)) return false;
      if (!Objects.equals(this.checkDirection, other.checkDirection)) return false;
      if (!Objects.equals(this.binaryIssueFilters, other.binaryIssueFilters)) return false;
      if (!Objects.equals(this.backwardIssueFilters, other.backwardIssueFilters)) return false;
      if (!Objects.equals(this.forwardIssueFilters, other.forwardIssueFilters)) return false;
      if (!Objects.equals(this.excludeAnnotations, other.excludeAnnotations)) return false;
      if (!Objects.equals(this.reportSignatureProblems, other.reportSignatureProblems)) return false;
      return true;
    }

    @Override
    public int hashCode() {
      int result = 1;
      result = 31 * result + Objects.hashCode(this.enabled);
      result = 31 * result + Objects.hashCode(this.previousVersions);
      result = 31 * result + Objects.hashCode(this.previousArtifacts);
      result = 31 * result + Objects.hashCode(this.checkDirection);
      result = 31 * result + Objects.hashCode(this.binaryIssueFilters);
      result = 31 * result + Objects.hashCode(this.backwardIssueFilters);
      result = 31 * result + Objects.hashCode(this.forwardIssueFilters);
      result = 31 * result + Objects.hashCode(this.excludeAnnotations);
      result = 31 * result + Objects.hashCode(this.reportSignatureProblems);
      return result;
    }

    @Override
    public String toString() {
      StringBuilder builder = new StringBuilder(500);
      builder.append(ModuleDefaults.class.getSimpleName()).append(" {");
      appendProperty(builder, "enabled", this.enabled);
      appendProperty(builder, "previousVersions", this.previousVersions);
      appendProperty(builder, "previousArtifacts", this.previousArtifacts);
      appendProperty(builder, "checkDirection", this.checkDirection);
      appendProperty(builder, "binaryIssueFilters", this.binaryIssueFilters);
      appendProperty(builder, "backwardIssueFilters", this.backwardIssueFilters);
      appendProperty(builder, "forwardIssueFilters", this.forwardIssueFilters);
      appendProperty(builder, "excludeAnnotations", this.excludeAnnotations);
      appendProperty(builder, "reportSignatureProblems", this.reportSignatureProblems);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public static final class ModuleOverride {
    public final Boolean enabled;

    public final List<@NonNull String> previousVersions;

    public final List<@NonNull String> previousArtifacts;

    public final CheckDirection checkDirection;

    public final List<@NonNull ProblemFilter> binaryIssueFilters;

    public final Map<@NonNull String, @NonNull List<@NonNull ProblemFilter>> backwardIssueFilters;

    public final Map<@NonNull String, @NonNull List<@NonNull ProblemFilter>> forwardIssueFilters;

    public final List<@NonNull String> excludeAnnotations;

    public final Boolean reportSignatureProblems;

    public ModuleOverride(@Named("enabled") Boolean enabled,
        @Named("previousVersions") List<@NonNull String> previousVersions,
        @Named("previousArtifacts") List<@NonNull String> previousArtifacts,
        @Named("checkDirection") CheckDirection checkDirection,
        @Named("binaryIssueFilters") List<@NonNull ProblemFilter> binaryIssueFilters,
        @Named("backwardIssueFilters") Map<@NonNull String, @NonNull List<@NonNull ProblemFilter>> backwardIssueFilters,
        @Named("forwardIssueFilters") Map<@NonNull String, @NonNull List<@NonNull ProblemFilter>> forwardIssueFilters,
        @Named("excludeAnnotations") List<@NonNull String> excludeAnnotations,
        @Named("reportSignatureProblems") Boolean reportSignatureProblems) {
      this.enabled = enabled;
      this.previousVersions = previousVersions;
      this.previousArtifacts = previousArtifacts;
      this.checkDirection = checkDirection;
      this.binaryIssueFilters = binaryIssueFilters;
      this.backwardIssueFilters = backwardIssueFilters;
      this.forwardIssueFilters = forwardIssueFilters;
      this.excludeAnnotations = excludeAnnotations;
      this.reportSignatureProblems = reportSignatureProblems;
    }

    public ModuleOverride withEnabled(Boolean enabled) {
      return new ModuleOverride(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleOverride withPreviousVersions(List<@NonNull String> previousVersions) {
      return new ModuleOverride(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleOverride withPreviousArtifacts(List<@NonNull String> previousArtifacts) {
      return new ModuleOverride(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleOverride withCheckDirection(CheckDirection checkDirection) {
      return new ModuleOverride(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleOverride withBinaryIssueFilters(List<@NonNull ProblemFilter> binaryIssueFilters) {
      return new ModuleOverride(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleOverride withBackwardIssueFilters(
        Map<@NonNull String, @NonNull List<@NonNull ProblemFilter>> backwardIssueFilters) {
      return new ModuleOverride(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleOverride withForwardIssueFilters(
        Map<@NonNull String, @NonNull List<@NonNull ProblemFilter>> forwardIssueFilters) {
      return new ModuleOverride(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleOverride withExcludeAnnotations(List<@NonNull String> excludeAnnotations) {
      return new ModuleOverride(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    public ModuleOverride withReportSignatureProblems(Boolean reportSignatureProblems) {
      return new ModuleOverride(enabled, previousVersions, previousArtifacts, checkDirection, binaryIssueFilters, backwardIssueFilters, forwardIssueFilters, excludeAnnotations, reportSignatureProblems);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      ModuleOverride other = (ModuleOverride) obj;
      if (!Objects.equals(this.enabled, other.enabled)) return false;
      if (!Objects.equals(this.previousVersions, other.previousVersions)) return false;
      if (!Objects.equals(this.previousArtifacts, other.previousArtifacts)) return false;
      if (!Objects.equals(this.checkDirection, other.checkDirection)) return false;
      if (!Objects.equals(this.binaryIssueFilters, other.binaryIssueFilters)) return false;
      if (!Objects.equals(this.backwardIssueFilters, other.backwardIssueFilters)) return false;
      if (!Objects.equals(this.forwardIssueFilters, other.forwardIssueFilters)) return false;
      if (!Objects.equals(this.excludeAnnotations, other.excludeAnnotations)) return false;
      if (!Objects.equals(this.reportSignatureProblems, other.reportSignatureProblems)) return false;
      return true;
    }

    @Override
    public int hashCode() {
      int result = 1;
      result = 31 * result + Objects.hashCode(this.enabled);
      result = 31 * result + Objects.hashCode(this.previousVersions);
      result = 31 * result + Objects.hashCode(this.previousArtifacts);
      result = 31 * result + Objects.hashCode(this.checkDirection);
      result = 31 * result + Objects.hashCode(this.binaryIssueFilters);
      result = 31 * result + Objects.hashCode(this.backwardIssueFilters);
      result = 31 * result + Objects.hashCode(this.forwardIssueFilters);
      result = 31 * result + Objects.hashCode(this.excludeAnnotations);
      result = 31 * result + Objects.hashCode(this.reportSignatureProblems);
      return result;
    }

    @Override
    public String toString() {
      StringBuilder builder = new StringBuilder(500);
      builder.append(ModuleOverride.class.getSimpleName()).append(" {");
      appendProperty(builder, "enabled", this.enabled);
      appendProperty(builder, "previousVersions", this.previousVersions);
      appendProperty(builder, "previousArtifacts", this.previousArtifacts);
      appendProperty(builder, "checkDirection", this.checkDirection);
      appendProperty(builder, "binaryIssueFilters", this.binaryIssueFilters);
      appendProperty(builder, "backwardIssueFilters", this.backwardIssueFilters);
      appendProperty(builder, "forwardIssueFilters", this.forwardIssueFilters);
      appendProperty(builder, "excludeAnnotations", this.excludeAnnotations);
      appendProperty(builder, "reportSignatureProblems", this.reportSignatureProblems);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public enum CheckDirection {
    BACKWARD("backward"),

    FORWARD("forward"),

    BOTH("both");

    private String value;

    private CheckDirection(String value) {
      this.value = value;
    }

    @Override
    public String toString() {
      return this.value;
    }
  }
}
