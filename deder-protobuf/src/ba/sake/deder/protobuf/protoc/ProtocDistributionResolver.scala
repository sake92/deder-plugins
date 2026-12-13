package ba.sake.deder.protobuf.protoc

import ba.sake.deder.plugin.{Dependency, TaskContext}
import ba.sake.deder.protobuf.config.ResolverSpec

object ProtocDistributionResolver {

  def resolve[Deps <: Tuple](
      ctx: TaskContext[Deps],
      spec: ResolverSpec,
      moduleRoot: os.Path,
      workspace: os.Path
  ): ResolvedExecutable =
    ExecutableResolverSupport.resolveExecutable(ctx, spec, moduleRoot, workspace, "protoc")
}
