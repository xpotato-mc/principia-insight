package dev.xpotato.mc.insight.client;

import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;

final class SpawnFloors {
    static final List<EntityType<?>> TYPES=List.of(EntityType.ZOMBIE,EntityType.SKELETON,EntityType.CREEPER,
            EntityType.SPIDER,EntityType.ENDERMAN,EntityType.SLIME,EntityType.MAGMA_CUBE);
    enum Mark { NOW, LATER, SPECIAL }
    record Floor(AABB box,Mark mark) {}

    // Test the upper bound of the random light sample, never consume world RNG.
    static Mark light(int block,int raw,int blockLimit,int maximum) {
        if (block>blockLimit || block>maximum) return null;
        return raw<=maximum?Mark.NOW:Mark.LATER;
    }

    static Mark check(ClientLevel level,BlockPos pos,EntityType<?> type) {
        if (!level.isLoaded(pos) || !SpawnPlacements.isSpawnPositionOk(type,level,pos)) return null;
        var bounds=type.getSpawnAABB(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        if (!level.noBlockCollision(null,bounds) || level.containsAnyLiquid(bounds)) return null;
        if (type==EntityType.MAGMA_CUBE) return level.dimension()==Level.NETHER?Mark.SPECIAL:null;
        int block=level.getBrightness(LightLayer.BLOCK,pos);
        if (type==EntityType.SLIME) {
            if (level.dimension()!=Level.OVERWORLD) return null;
            if (pos.getY()<40) return Mark.SPECIAL; // Client cannot verify slime chunks.
            if (pos.getY()<=50 || pos.getY()>=70 || !level.getBiome(pos).is(BiomeTags.ALLOWS_SURFACE_SLIME_SPAWNS)) return null;
            var mark=light(block,level.getMaxLocalRawBrightness(pos),7,7);
            return mark==Mark.NOW && level.getMoonBrightness()==0?Mark.LATER:mark;
        }
        var dimension=level.dimensionType();
        int raw=level.isThundering()?level.getMaxLocalRawBrightness(pos,10):level.getMaxLocalRawBrightness(pos);
        return light(block,raw,dimension.monsterSpawnBlockLightLimit(),dimension.monsterSpawnLightTest().getMaxValue());
    }

    static void scan(ClientLevel level,BlockPos origin,int profile,List<Floor> floors) {
        floors.clear();
        var type=TYPES.get(profile);
        for (var pos:BlockPos.betweenClosed(origin.offset(-4,-2,-4),origin.offset(4,2,4))) {
            var mark=check(level,pos,type);
            if (mark!=null) floors.add(new Floor(new AABB(pos.getX()+.27,pos.getY()+.015,pos.getZ()+.27,
                    pos.getX()+.73,pos.getY()+.025,pos.getZ()+.73),mark));
        }
    }
}
