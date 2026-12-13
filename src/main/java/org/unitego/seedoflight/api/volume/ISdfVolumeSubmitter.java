package org.unitego.seedoflight.api.volume;

/// 消费一次提交的世界空间切割体，不依赖实体、注册表或特定渲染后端。
///
/// 同一提取快照可能因视角或渲染通道被提交多次。延期处理时只保留不可变的程序和位姿，
/// 调用本身不保证位于 GPU 执行阶段，也不表示每实体每 tick 仅调用一次。
@FunctionalInterface
public interface ISdfVolumeSubmitter {
	public void submit(SdfProgram program, SdfPlacement worldPlacement);
}