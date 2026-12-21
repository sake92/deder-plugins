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

public final class Pkl {
  public final @NonNull PklPluginConfig config;

  public Pkl(@Named("config") @NonNull PklPluginConfig config) {
    this.config = config;
  }

  public Pkl withConfig(@NonNull PklPluginConfig config) {
    return new Pkl(config);
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj) return true;
    if (obj == null) return false;
    if (this.getClass() != obj.getClass()) return false;
    Pkl other = (Pkl) obj;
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
    builder.append(Pkl.class.getSimpleName()).append(" {");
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

  public static final class PklPlugin extends DederPlugins.DederPlugin {
    public final @NonNull String version;

    public final @NonNull PklPluginConfig config;

    public PklPlugin(@Named("id") @NonNull String id,
        @Named("deps") @NonNull List<@NonNull String> deps,
        @Named("version") @NonNull String version,
        @Named("config") @NonNull PklPluginConfig config) {
      super(id, deps);
      this.version = version;
      this.config = config;
    }

    public PklPlugin withId(@NonNull String id) {
      return new PklPlugin(id, deps, version, config);
    }

    public PklPlugin withDeps(@NonNull List<@NonNull String> deps) {
      return new PklPlugin(id, deps, version, config);
    }

    public PklPlugin withVersion(@NonNull String version) {
      return new PklPlugin(id, deps, version, config);
    }

    public PklPlugin withConfig(@NonNull PklPluginConfig config) {
      return new PklPlugin(id, deps, version, config);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      PklPlugin other = (PklPlugin) obj;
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
      builder.append(PklPlugin.class.getSimpleName()).append(" {");
      appendProperty(builder, "id", this.id);
      appendProperty(builder, "deps", this.deps);
      appendProperty(builder, "version", this.version);
      appendProperty(builder, "config", this.config);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public static final class PklPluginConfig {
    public final @NonNull ModuleDefaults defaults;

    public final @NonNull Map<@NonNull String, @NonNull ModuleOverride> modules;

    public PklPluginConfig(@Named("defaults") @NonNull ModuleDefaults defaults,
        @Named("modules") @NonNull Map<@NonNull String, @NonNull ModuleOverride> modules) {
      this.defaults = defaults;
      this.modules = modules;
    }

    public PklPluginConfig withDefaults(@NonNull ModuleDefaults defaults) {
      return new PklPluginConfig(defaults, modules);
    }

    public PklPluginConfig withModules(
        @NonNull Map<@NonNull String, @NonNull ModuleOverride> modules) {
      return new PklPluginConfig(defaults, modules);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      PklPluginConfig other = (PklPluginConfig) obj;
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
      builder.append(PklPluginConfig.class.getSimpleName()).append(" {");
      appendProperty(builder, "defaults", this.defaults);
      appendProperty(builder, "modules", this.modules);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public static final class ModuleDefaults {
    public final boolean enabled;

    public final String pklVersion;

    public final @NonNull JavaCodegen javaCodegen;

    public ModuleDefaults(@Named("enabled") boolean enabled, @Named("pklVersion") String pklVersion,
        @Named("javaCodegen") @NonNull JavaCodegen javaCodegen) {
      this.enabled = enabled;
      this.pklVersion = pklVersion;
      this.javaCodegen = javaCodegen;
    }

    public ModuleDefaults withEnabled(boolean enabled) {
      return new ModuleDefaults(enabled, pklVersion, javaCodegen);
    }

    public ModuleDefaults withPklVersion(String pklVersion) {
      return new ModuleDefaults(enabled, pklVersion, javaCodegen);
    }

    public ModuleDefaults withJavaCodegen(@NonNull JavaCodegen javaCodegen) {
      return new ModuleDefaults(enabled, pklVersion, javaCodegen);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      ModuleDefaults other = (ModuleDefaults) obj;
      if (!Objects.equals(this.enabled, other.enabled)) return false;
      if (!Objects.equals(this.pklVersion, other.pklVersion)) return false;
      if (!Objects.equals(this.javaCodegen, other.javaCodegen)) return false;
      return true;
    }

    @Override
    public int hashCode() {
      int result = 1;
      result = 31 * result + Objects.hashCode(this.enabled);
      result = 31 * result + Objects.hashCode(this.pklVersion);
      result = 31 * result + Objects.hashCode(this.javaCodegen);
      return result;
    }

    @Override
    public String toString() {
      StringBuilder builder = new StringBuilder(200);
      builder.append(ModuleDefaults.class.getSimpleName()).append(" {");
      appendProperty(builder, "enabled", this.enabled);
      appendProperty(builder, "pklVersion", this.pklVersion);
      appendProperty(builder, "javaCodegen", this.javaCodegen);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public static final class JavaCodegen {
    public final @NonNull List<@NonNull String> sourceModules;

    public final String nonNullAnnotation;

    public final String paramsAnnotation;

    public final boolean generateGetters;

    public final boolean generateJavadoc;

    public final boolean implementSerializable;

    public final boolean addGeneratedAnnotation;

    public final @NonNull Map<@NonNull String, @NonNull String> renames;

    public final @NonNull List<@NonNull String> jvmArgs;

    public JavaCodegen(@Named("sourceModules") @NonNull List<@NonNull String> sourceModules,
        @Named("nonNullAnnotation") String nonNullAnnotation,
        @Named("paramsAnnotation") String paramsAnnotation,
        @Named("generateGetters") boolean generateGetters,
        @Named("generateJavadoc") boolean generateJavadoc,
        @Named("implementSerializable") boolean implementSerializable,
        @Named("addGeneratedAnnotation") boolean addGeneratedAnnotation,
        @Named("renames") @NonNull Map<@NonNull String, @NonNull String> renames,
        @Named("jvmArgs") @NonNull List<@NonNull String> jvmArgs) {
      this.sourceModules = sourceModules;
      this.nonNullAnnotation = nonNullAnnotation;
      this.paramsAnnotation = paramsAnnotation;
      this.generateGetters = generateGetters;
      this.generateJavadoc = generateJavadoc;
      this.implementSerializable = implementSerializable;
      this.addGeneratedAnnotation = addGeneratedAnnotation;
      this.renames = renames;
      this.jvmArgs = jvmArgs;
    }

    public JavaCodegen withSourceModules(@NonNull List<@NonNull String> sourceModules) {
      return new JavaCodegen(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegen withNonNullAnnotation(String nonNullAnnotation) {
      return new JavaCodegen(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegen withParamsAnnotation(String paramsAnnotation) {
      return new JavaCodegen(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegen withGenerateGetters(boolean generateGetters) {
      return new JavaCodegen(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegen withGenerateJavadoc(boolean generateJavadoc) {
      return new JavaCodegen(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegen withImplementSerializable(boolean implementSerializable) {
      return new JavaCodegen(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegen withAddGeneratedAnnotation(boolean addGeneratedAnnotation) {
      return new JavaCodegen(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegen withRenames(@NonNull Map<@NonNull String, @NonNull String> renames) {
      return new JavaCodegen(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegen withJvmArgs(@NonNull List<@NonNull String> jvmArgs) {
      return new JavaCodegen(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      JavaCodegen other = (JavaCodegen) obj;
      if (!Objects.equals(this.sourceModules, other.sourceModules)) return false;
      if (!Objects.equals(this.nonNullAnnotation, other.nonNullAnnotation)) return false;
      if (!Objects.equals(this.paramsAnnotation, other.paramsAnnotation)) return false;
      if (!Objects.equals(this.generateGetters, other.generateGetters)) return false;
      if (!Objects.equals(this.generateJavadoc, other.generateJavadoc)) return false;
      if (!Objects.equals(this.implementSerializable, other.implementSerializable)) return false;
      if (!Objects.equals(this.addGeneratedAnnotation, other.addGeneratedAnnotation)) return false;
      if (!Objects.equals(this.renames, other.renames)) return false;
      if (!Objects.equals(this.jvmArgs, other.jvmArgs)) return false;
      return true;
    }

    @Override
    public int hashCode() {
      int result = 1;
      result = 31 * result + Objects.hashCode(this.sourceModules);
      result = 31 * result + Objects.hashCode(this.nonNullAnnotation);
      result = 31 * result + Objects.hashCode(this.paramsAnnotation);
      result = 31 * result + Objects.hashCode(this.generateGetters);
      result = 31 * result + Objects.hashCode(this.generateJavadoc);
      result = 31 * result + Objects.hashCode(this.implementSerializable);
      result = 31 * result + Objects.hashCode(this.addGeneratedAnnotation);
      result = 31 * result + Objects.hashCode(this.renames);
      result = 31 * result + Objects.hashCode(this.jvmArgs);
      return result;
    }

    @Override
    public String toString() {
      StringBuilder builder = new StringBuilder(500);
      builder.append(JavaCodegen.class.getSimpleName()).append(" {");
      appendProperty(builder, "sourceModules", this.sourceModules);
      appendProperty(builder, "nonNullAnnotation", this.nonNullAnnotation);
      appendProperty(builder, "paramsAnnotation", this.paramsAnnotation);
      appendProperty(builder, "generateGetters", this.generateGetters);
      appendProperty(builder, "generateJavadoc", this.generateJavadoc);
      appendProperty(builder, "implementSerializable", this.implementSerializable);
      appendProperty(builder, "addGeneratedAnnotation", this.addGeneratedAnnotation);
      appendProperty(builder, "renames", this.renames);
      appendProperty(builder, "jvmArgs", this.jvmArgs);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public static final class ModuleOverride {
    public final Boolean enabled;

    public final String pklVersion;

    public final @NonNull JavaCodegenOverride javaCodegen;

    public ModuleOverride(@Named("enabled") Boolean enabled, @Named("pklVersion") String pklVersion,
        @Named("javaCodegen") @NonNull JavaCodegenOverride javaCodegen) {
      this.enabled = enabled;
      this.pklVersion = pklVersion;
      this.javaCodegen = javaCodegen;
    }

    public ModuleOverride withEnabled(Boolean enabled) {
      return new ModuleOverride(enabled, pklVersion, javaCodegen);
    }

    public ModuleOverride withPklVersion(String pklVersion) {
      return new ModuleOverride(enabled, pklVersion, javaCodegen);
    }

    public ModuleOverride withJavaCodegen(@NonNull JavaCodegenOverride javaCodegen) {
      return new ModuleOverride(enabled, pklVersion, javaCodegen);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      ModuleOverride other = (ModuleOverride) obj;
      if (!Objects.equals(this.enabled, other.enabled)) return false;
      if (!Objects.equals(this.pklVersion, other.pklVersion)) return false;
      if (!Objects.equals(this.javaCodegen, other.javaCodegen)) return false;
      return true;
    }

    @Override
    public int hashCode() {
      int result = 1;
      result = 31 * result + Objects.hashCode(this.enabled);
      result = 31 * result + Objects.hashCode(this.pklVersion);
      result = 31 * result + Objects.hashCode(this.javaCodegen);
      return result;
    }

    @Override
    public String toString() {
      StringBuilder builder = new StringBuilder(200);
      builder.append(ModuleOverride.class.getSimpleName()).append(" {");
      appendProperty(builder, "enabled", this.enabled);
      appendProperty(builder, "pklVersion", this.pklVersion);
      appendProperty(builder, "javaCodegen", this.javaCodegen);
      builder.append("\n}");
      return builder.toString();
    }
  }

  public static final class JavaCodegenOverride {
    public final List<@NonNull String> sourceModules;

    public final String nonNullAnnotation;

    public final String paramsAnnotation;

    public final Boolean generateGetters;

    public final Boolean generateJavadoc;

    public final Boolean implementSerializable;

    public final Boolean addGeneratedAnnotation;

    public final Map<@NonNull String, @NonNull String> renames;

    public final List<@NonNull String> jvmArgs;

    public JavaCodegenOverride(@Named("sourceModules") List<@NonNull String> sourceModules,
        @Named("nonNullAnnotation") String nonNullAnnotation,
        @Named("paramsAnnotation") String paramsAnnotation,
        @Named("generateGetters") Boolean generateGetters,
        @Named("generateJavadoc") Boolean generateJavadoc,
        @Named("implementSerializable") Boolean implementSerializable,
        @Named("addGeneratedAnnotation") Boolean addGeneratedAnnotation,
        @Named("renames") Map<@NonNull String, @NonNull String> renames,
        @Named("jvmArgs") List<@NonNull String> jvmArgs) {
      this.sourceModules = sourceModules;
      this.nonNullAnnotation = nonNullAnnotation;
      this.paramsAnnotation = paramsAnnotation;
      this.generateGetters = generateGetters;
      this.generateJavadoc = generateJavadoc;
      this.implementSerializable = implementSerializable;
      this.addGeneratedAnnotation = addGeneratedAnnotation;
      this.renames = renames;
      this.jvmArgs = jvmArgs;
    }

    public JavaCodegenOverride withSourceModules(List<@NonNull String> sourceModules) {
      return new JavaCodegenOverride(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegenOverride withNonNullAnnotation(String nonNullAnnotation) {
      return new JavaCodegenOverride(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegenOverride withParamsAnnotation(String paramsAnnotation) {
      return new JavaCodegenOverride(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegenOverride withGenerateGetters(Boolean generateGetters) {
      return new JavaCodegenOverride(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegenOverride withGenerateJavadoc(Boolean generateJavadoc) {
      return new JavaCodegenOverride(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegenOverride withImplementSerializable(Boolean implementSerializable) {
      return new JavaCodegenOverride(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegenOverride withAddGeneratedAnnotation(Boolean addGeneratedAnnotation) {
      return new JavaCodegenOverride(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegenOverride withRenames(Map<@NonNull String, @NonNull String> renames) {
      return new JavaCodegenOverride(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    public JavaCodegenOverride withJvmArgs(List<@NonNull String> jvmArgs) {
      return new JavaCodegenOverride(sourceModules, nonNullAnnotation, paramsAnnotation, generateGetters, generateJavadoc, implementSerializable, addGeneratedAnnotation, renames, jvmArgs);
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) return true;
      if (obj == null) return false;
      if (this.getClass() != obj.getClass()) return false;
      JavaCodegenOverride other = (JavaCodegenOverride) obj;
      if (!Objects.equals(this.sourceModules, other.sourceModules)) return false;
      if (!Objects.equals(this.nonNullAnnotation, other.nonNullAnnotation)) return false;
      if (!Objects.equals(this.paramsAnnotation, other.paramsAnnotation)) return false;
      if (!Objects.equals(this.generateGetters, other.generateGetters)) return false;
      if (!Objects.equals(this.generateJavadoc, other.generateJavadoc)) return false;
      if (!Objects.equals(this.implementSerializable, other.implementSerializable)) return false;
      if (!Objects.equals(this.addGeneratedAnnotation, other.addGeneratedAnnotation)) return false;
      if (!Objects.equals(this.renames, other.renames)) return false;
      if (!Objects.equals(this.jvmArgs, other.jvmArgs)) return false;
      return true;
    }

    @Override
    public int hashCode() {
      int result = 1;
      result = 31 * result + Objects.hashCode(this.sourceModules);
      result = 31 * result + Objects.hashCode(this.nonNullAnnotation);
      result = 31 * result + Objects.hashCode(this.paramsAnnotation);
      result = 31 * result + Objects.hashCode(this.generateGetters);
      result = 31 * result + Objects.hashCode(this.generateJavadoc);
      result = 31 * result + Objects.hashCode(this.implementSerializable);
      result = 31 * result + Objects.hashCode(this.addGeneratedAnnotation);
      result = 31 * result + Objects.hashCode(this.renames);
      result = 31 * result + Objects.hashCode(this.jvmArgs);
      return result;
    }

    @Override
    public String toString() {
      StringBuilder builder = new StringBuilder(500);
      builder.append(JavaCodegenOverride.class.getSimpleName()).append(" {");
      appendProperty(builder, "sourceModules", this.sourceModules);
      appendProperty(builder, "nonNullAnnotation", this.nonNullAnnotation);
      appendProperty(builder, "paramsAnnotation", this.paramsAnnotation);
      appendProperty(builder, "generateGetters", this.generateGetters);
      appendProperty(builder, "generateJavadoc", this.generateJavadoc);
      appendProperty(builder, "implementSerializable", this.implementSerializable);
      appendProperty(builder, "addGeneratedAnnotation", this.addGeneratedAnnotation);
      appendProperty(builder, "renames", this.renames);
      appendProperty(builder, "jvmArgs", this.jvmArgs);
      builder.append("\n}");
      return builder.toString();
    }
  }
}
