package dev.xpotato.mc.insight;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.*;

/** Group and layout travel as enums, independent of client locale. */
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
        return arrange(stacks,size,0);
    }

    ItemStack[] arrange(List<ItemStack> stacks,int size,int locks) {
        if (size<=0 || size%9!=0 || (locks!=0 && size!=27) || (locks>>>27)!=0
                || stacks.size()>size-Integer.bitCount(locks)) throw new IllegalArgumentException("Invalid grid");
        var keys=new IdentityHashMap<ItemStack,String>();
        for (var stack:stacks) keys.put(stack,key(stack));
        var byItem=Comparator.comparing((ItemStack s)->BuiltInRegistries.ITEM.getKey(s.getItem()));
        stacks.sort(group==Group.ITEM ? byItem : Comparator.comparing((ItemStack s)->keys.get(s)).thenComparing(byItem));
        var result=new ItemStack[size];
        Arrays.fill(result,ItemStack.EMPTY);
        int length=layout==Layout.COLUMNS ? size/9 : 9;
        // Keep the original row/column boundaries even when locked slots make holes.
        int[] free=new int[size-Integer.bitCount(locks)];
        int n=0;
        for (int i=0;i<size;i++) {
            int slot=layout==Layout.COLUMNS ? (i%length)*9+i/length : i;
            if ((locks & (1<<slot))==0) free[n++]=i;
        }
        int cursor=0;
        String last=null;
        for (int i=0;i<stacks.size();i++) {
            var stack=stacks.get(i);
            String k=keys.get(stack);
            if (layout!=Layout.PACK && cursor>0 && !k.equals(last)) {
                int previous=free[cursor-1]/length;
                int next=cursor;
                while (next<free.length && free[next]/length==previous) next++;
                if (next+stacks.size()-i<=free.length) cursor=next;
            }
            int index=free[cursor++];
            int slot=layout==Layout.COLUMNS ? (index%length)*9+index/length : index;
            result[slot]=stack;
            last=k;
        }
        return result;
    }
}
