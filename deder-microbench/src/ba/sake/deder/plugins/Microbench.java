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

public final class Microbench {
  public final @NonNull MicrobenchPluginConfig config;

  public Microbench(@Named("config") @NonNull MicrobenchPluginConfig config) {
    this.config = config;
  }

  public Microbench withConfig(@NonNull MicrobenchPluginConfig config) {
    return new Microbench(config);
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj) return true;
    if (obj == null) return false;
    if (this.getClass() != obj.getClass()) return false;
    Microbench other = (Microbench) obj;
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
    builder.append(Microbench.class.getSimpleName()).append(" {");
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

  public static final class MicrobenchPlugin extends DederPlugins.DederPlugin {
    public final @NonNull String version;

    public final @NonNull MicrobenchPluginConfig config;

    public MicrobenchPlugin(@Named("id") @NonNull String id,
        @Named("deps") @NonNull List<@NonNull String> deps,
        @Named("version") @NonNull String version,
        @Named("config") @NonNull MicrobenchPluginConfig config) {
      super(id, deps);
      this.version = version;
      this.config = config;
    }

    public MicrobenchPlugin withId(@NonNull String id) {
      return new MicrobenchPlugin(id, deps, version, config);
    }

    public MicrobenchPlugin withDeps(@NonNull List<@NonNull String> deps) {
      return new MicrobenchPlugin(id, deps, version, config);
    }

    public MicrobenchPlugin withVersion(@NonNull String version) {
      return new MicrobenchPlugin(id, deps, version, config);
    }

    public MicrobenchPlugin withConfig(@NonNull MicrobenchPluginConfig config) {
      return new MicrobenchPlugin(id, deps, version, config);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      MicrobenchPlugin other = (MicrobenchPlugin) obj;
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
      builder.append(MicrobenchPlugin.class.getSimpleName()).append(" {");
      appendProperty(builder, "id", this.id);
      appendProperty(builder, "deps", this.deps);
      appendProperty(builder, "version", this.version);
      appendProperty(builder, "config", this.config);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public static final class MicrobenchPluginConfig {
    public final @NonNull ModuleDefaults defaults;

    public final @NonNull Map<@NonNull String, @NonNull ModuleOverride> modules;

    public MicrobenchPluginConfig(@Named("defaults") @NonNull ModuleDefaults defaults,
        @Named("modules") @NonNull Map<@NonNull String, @NonNull ModuleOverride> modules) {
      this.defaults = defaults;
      this.modules = modules;
    }

    public MicrobenchPluginConfig withDefaults(@NonNull ModuleDefaults defaults) {
      return new MicrobenchPluginConfig(defaults, modules);
    }

    public MicrobenchPluginConfig withModules(
        @NonNull Map<@NonNull String, @NonNull ModuleOverride> modules) {
      return new MicrobenchPluginConfig(defaults, modules);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      MicrobenchPluginConfig other = (MicrobenchPluginConfig) obj;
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
      builder.append(MicrobenchPluginConfig.class.getSimpleName()).append(" {");
      appendProperty(builder, "defaults", this.defaults);
      appendProperty(builder, "modules", this.modules);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public static final class ModuleDefaults {
    public final boolean enabled;

    public final @NonNull String microbenchVersion;

    public final @NonNull List<@NonNull String> benchmarkClasses;

    public final @NonNull List<@NonNull String> excludedClasses;

    public final @NonNull List<@NonNull String> jvmOptions;

    public final @NonNull String node;

    public final @NonNull List<@NonNull String> nodeOptions;

    public ModuleDefaults(@Named("enabled") boolean enabled,
        @Named("microbenchVersion") @NonNull String microbenchVersion,
        @Named("benchmarkClasses") @NonNull List<@NonNull String> benchmarkClasses,
        @Named("excludedClasses") @NonNull List<@NonNull String> excludedClasses,
        @Named("jvmOptions") @NonNull List<@NonNull String> jvmOptions,
        @Named("node") @NonNull String node,
        @Named("nodeOptions") @NonNull List<@NonNull String> nodeOptions) {
      this.enabled = enabled;
      this.microbenchVersion = microbenchVersion;
      this.benchmarkClasses = benchmarkClasses;
      this.excludedClasses = excludedClasses;
      this.jvmOptions = jvmOptions;
      this.node = node;
      this.nodeOptions = nodeOptions;
    }

    public ModuleDefaults withEnabled(boolean enabled) {
      return new ModuleDefaults(enabled, microbenchVersion, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    public ModuleDefaults withMicrobenchVersion(@NonNull String microbenchVersion) {
      return new ModuleDefaults(enabled, microbenchVersion, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    public ModuleDefaults withBenchmarkClasses(@NonNull List<@NonNull String> benchmarkClasses) {
      return new ModuleDefaults(enabled, microbenchVersion, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    public ModuleDefaults withExcludedClasses(@NonNull List<@NonNull String> excludedClasses) {
      return new ModuleDefaults(enabled, microbenchVersion, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    public ModuleDefaults withJvmOptions(@NonNull List<@NonNull String> jvmOptions) {
      return new ModuleDefaults(enabled, microbenchVersion, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    public ModuleDefaults withNode(@NonNull String node) {
      return new ModuleDefaults(enabled, microbenchVersion, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    public ModuleDefaults withNodeOptions(@NonNull List<@NonNull String> nodeOptions) {
      return new ModuleDefaults(enabled, microbenchVersion, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      ModuleDefaults other = (ModuleDefaults) obj;
      if (!Objects.equals(this.enabled, other.enabled)) return false;
      if (!Objects.equals(this.microbenchVersion, other.microbenchVersion)) return false;
      if (!Objects.equals(this.benchmarkClasses, other.benchmarkClasses)) return false;
      if (!Objects.equals(this.excludedClasses, other.excludedClasses)) return false;
      if (!Objects.equals(this.jvmOptions, other.jvmOptions)) return false;
      if (!Objects.equals(this.node, other.node)) return false;
      if (!Objects.equals(this.nodeOptions, other.nodeOptions)) return false;
      return true;
    }

    @Override
    public int hashCode() {
      int result = 1;
      result = 31 * result + Objects.hashCode(this.enabled);
      result = 31 * result + Objects.hashCode(this.microbenchVersion);
      result = 31 * result + Objects.hashCode(this.benchmarkClasses);
      result = 31 * result + Objects.hashCode(this.excludedClasses);
      result = 31 * result + Objects.hashCode(this.jvmOptions);
      result = 31 * result + Objects.hashCode(this.node);
      result = 31 * result + Objects.hashCode(this.nodeOptions);
      return result;
    }

    @Override
    public String toString() {
      StringBuilder builder = new StringBuilder(400);
      builder.append(ModuleDefaults.class.getSimpleName()).append(" {");
      appendProperty(builder, "enabled", this.enabled);
      appendProperty(builder, "microbenchVersion", this.microbenchVersion);
      appendProperty(builder, "benchmarkClasses", this.benchmarkClasses);
      appendProperty(builder, "excludedClasses", this.excludedClasses);
      appendProperty(builder, "jvmOptions", this.jvmOptions);
      appendProperty(builder, "node", this.node);
      appendProperty(builder, "nodeOptions", this.nodeOptions);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public static final class ModuleOverride {
    public final Boolean enabled;

    public final List<@NonNull String> benchmarkClasses;

    public final List<@NonNull String> excludedClasses;

    public final List<@NonNull String> jvmOptions;

    public final String node;

    public final List<@NonNull String> nodeOptions;

    public ModuleOverride(@Named("enabled") Boolean enabled,
        @Named("benchmarkClasses") List<@NonNull String> benchmarkClasses,
        @Named("excludedClasses") List<@NonNull String> excludedClasses,
        @Named("jvmOptions") List<@NonNull String> jvmOptions, @Named("node") String node,
        @Named("nodeOptions") List<@NonNull String> nodeOptions) {
      this.enabled = enabled;
      this.benchmarkClasses = benchmarkClasses;
      this.excludedClasses = excludedClasses;
      this.jvmOptions = jvmOptions;
      this.node = node;
      this.nodeOptions = nodeOptions;
    }

    public ModuleOverride withEnabled(Boolean enabled) {
      return new ModuleOverride(enabled, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    public ModuleOverride withBenchmarkClasses(List<@NonNull String> benchmarkClasses) {
      return new ModuleOverride(enabled, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    public ModuleOverride withExcludedClasses(List<@NonNull String> excludedClasses) {
      return new ModuleOverride(enabled, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    public ModuleOverride withJvmOptions(List<@NonNull String> jvmOptions) {
      return new ModuleOverride(enabled, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    public ModuleOverride withNode(String node) {
      return new ModuleOverride(enabled, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    public ModuleOverride withNodeOptions(List<@NonNull String> nodeOptions) {
      return new ModuleOverride(enabled, benchmarkClasses, excludedClasses, jvmOptions, node, nodeOptions);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      ModuleOverride other = (ModuleOverride) obj;
      if (!Objects.equals(this.enabled, other.enabled)) return false;
      if (!Objects.equals(this.benchmarkClasses, other.benchmarkClasses)) return false;
      if (!Objects.equals(this.excludedClasses, other.excludedClasses)) return false;
      if (!Objects.equals(this.jvmOptions, other.jvmOptions)) return false;
      if (!Objects.equals(this.node, other.node)) return false;
      if (!Objects.equals(this.nodeOptions, other.nodeOptions)) return false;
      return true;
    }

    @Override
    public int hashCode() {
      int result = 1;
      result = 31 * result + Objects.hashCode(this.enabled);
      result = 31 * result + Objects.hashCode(this.benchmarkClasses);
      result = 31 * result + Objects.hashCode(this.excludedClasses);
      result = 31 * result + Objects.hashCode(this.jvmOptions);
      result = 31 * result + Objects.hashCode(this.node);
      result = 31 * result + Objects.hashCode(this.nodeOptions);
      return result;
    }

    @Override
    public String toString() {
      StringBuilder builder = new StringBuilder(350);
      builder.append(ModuleOverride.class.getSimpleName()).append(" {");
      appendProperty(builder, "enabled", this.enabled);
      appendProperty(builder, "benchmarkClasses", this.benchmarkClasses);
      appendProperty(builder, "excludedClasses", this.excludedClasses);
      appendProperty(builder, "jvmOptions", this.jvmOptions);
      appendProperty(builder, "node", this.node);
      appendProperty(builder, "nodeOptions", this.nodeOptions);
      builder.append("\n}");
      return builder.toString();
    }
  }
}
