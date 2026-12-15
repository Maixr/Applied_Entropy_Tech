package com.maixr.entropytech.content.crafting;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;

import com.maixr.entropytech.registry.EntropyBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** 烈焰人自习室方块：外观/加热沿用烈焰人燃烧室，方块实体换成我们自己的。 */
public class BlazeStudyRoomBlock extends BlazeBurnerBlock {

    public BlazeStudyRoomBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlazeStudyRoomBlockEntity(EntropyBlockEntities.BLAZE_STUDY_ROOM.get(), pos, state);
    }

    @Override
    public BlockEntityType<? extends BlazeBurnerBlockEntity> getBlockEntityType() {
        return EntropyBlockEntities.BLAZE_STUDY_ROOM.get();
    }

    @Override
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public Class<BlazeBurnerBlockEntity> getBlockEntityClass() {
        return (Class) BlazeStudyRoomBlockEntity.class;
    }
}