package dev.xpotato.mc.insight;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.*;

/** Indices travel in the packet, never stacks, slot numbers or localized sort keys. */
public record SortOrder(Group group, Layout layout) {
    public enum Group { ITEM, GENRE, MOD }
    public enum Layout { PACK, ROWS, COLUMNS }
    public static final SortOrder DEFAULT = new SortOrder(Group.ITEM,Layout.PACK);

    void write(FriendlyByteBuf buf) {
        buf.writeEnum(group);
        buf.writeEnum(layout);
    }

    static SortOrder read(FriendlyByteBuf buf) {
        return new SortOrder(buf.readEnum(Group.class),buf.readEnum(Layout.class));
    }

    private enum Genre { BLOCKS, TOOLS, COMBAT, FOOD, MATERIALS, OTHER }

    private static Genre genre(ItemStack stack) {
        Item item=stack.getItem();
        if (stack.has(DataComponents.FOOD)) return Genre.FOOD;
        if (item instanceof ArmorItem || item instanceof SwordItem || item instanceof ProjectileWeaponItem
                || item instanceof ShieldItem || item instanceof TridentItem || item instanceof ArrowItem)
            return Genre.COMBAT;
        if (stack.has(DataComponents.TOOL) || item instanceof TieredItem || item instanceof ShearsItem
                || item instanceof FishingRodItem) return Genre.TOOLS;
        if (item instanceof BlockItem) return Genre.BLOCKS;
        if (stack.getTags().anyMatch(t->{
            var id=t.location();
            if (!id.getNamespace().equals("c")) return false;
            String path=id.getPath();
            int slash=path.indexOf('/');
            return switch(slash<0?path:path.substring(0,slash)) {
                case "ingots","nuggets","raw_materials","gems","dusts","plates","rods","wires" -> true;
                default -> false;
            };
        })) return Genre.MATERIALS;
        return Genre.OTHER;
    }

    private String key(ItemStack stack) {
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        return switch(group) {
            case ITEM -> id.toString();
            case GENRE -> genre(stack).name();
            case MOD -> id.getNamespace();
        };
    }

    public ItemStack[] arrange(List<ItemStack> stacks,int size) {
        if (size%9!=0 || stacks.size()>size) throw new IllegalArgumentException("Invalid grid");
        var keys=new IdentityHashMap<ItemStack,String>();
        for (var stack:stacks) keys.put(stack,key(stack));
        var byItem=Comparator.comparing((ItemStack s)->BuiltInRegistries.ITEM.getKey(s.getItem()));
        stacks.sort(group==Group.ITEM ? byItem : Comparator.comparing((ItemStack s)->keys.get(s)).thenComparing(byItem));
        var result=new ItemStack[size];
        Arrays.fill(result,ItemStack.EMPTY);
        int length=layout==Layout.COLUMNS ? size/9 : 9;
        int cursor=0;
        String last=null;
        for (int i=0;i<stacks.size();i++) {
            var stack=stacks.get(i);
            String k=keys.get(stack);
            // Only reserve a gap if every remaining stack still fits.
            if (layout!=Layout.PACK && !k.equals(last) && cursor%length!=0) {
                int next=cursor+length-cursor%length;
                if (next+stacks.size()-i<=size) cursor=next;
            }
            int slot=layout==Layout.COLUMNS ? (cursor%length)*9+cursor/length : cursor;
            result[slot]=stack;
            cursor++;
            last=k;
        }
        return result;
    }
}
