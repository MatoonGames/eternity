package com.matoon.eternity.entity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.common.util.Constants;

import java.util.ArrayList;
import java.util.List;

/**
 * A synthezoid's programming, written onto its chip at the Synthezoid Terminal ({@code block.TileSynthTerminal}) and
 * run by it ({@link EntitySynthezoid}) every half second. A program is a list of rules, read top to bottom; a rule is
 * a stack of blocks, as in a block-coding editor: one <b>WHEN</b> block (what sets it off), any number of <b>IF</b>
 * blocks (all must hold), and one or more <b>DO</b> blocks (what it then does). Some blocks take a parameter: a
 * number, a kind of target, a move, or a player's name.
 * <p>
 * Its standing orders (IGNORE, PRIORITISE) hold for as long as their rule does; its commands (ATTACK, FLEE, RETURN,
 * STAY, FOLLOW, a move, SHUT DOWN, SELF-DESTRUCT) are carried out when it fires. ATTACK and PRIORITISE let a
 * synthezoid strike first, which unprogrammed it never would.
 */
public final class SynthProgram {

    /** Where a block goes in a rule, and its colour in the editor. */
    public enum Category {
        WHEN(0xFFE8A21E), IF(0xFF3A8FE0), DO(0xFFD9485A);

        public final int colour;

        Category(int colour) {
            this.colour = colour;
        }
    }

    /** What a block's parameter is. */
    public enum Param {
        NONE, NUMBER, TARGET, MOVE, TEXT
    }

    /** Kinds of target, for ATTACK, PRIORITISE, IGNORE and IF TARGET IS. */
    public enum Target {
        HOSTILES("hostile mobs"), OWNER_ATTACKER("whoever hurts me"), SELF_ATTACKER("whoever hurts it"), PLAYERS("players"),
        NAMED("the player named"), BOSSES("bosses"), SYNTHEZOIDS("other synthezoids"), UNDEAD("the undead"), ANYTHING("anything");

        public final String label;

        Target(String label) {
            this.label = label;
        }
    }

    /** Moves it can be told to make next. */
    public enum Move {
        PHASE("phase strike"), COMBO("combo"), DROP("density drop"), BEAM("beam"), VOLLEY("volley");

        public final String label;

        Move(String label) {
            this.label = label;
        }
    }

    /** Every block there is: its category, how it reads, its parameter and that parameter's range. */
    public enum Type {
        // WHEN
        ALWAYS(Category.WHEN, "always", Param.NONE, 0, 0, 0, 0),
        BOOTED(Category.WHEN, "it powers on", Param.NONE, 0, 0, 0, 0),
        OWNER_HURT(Category.WHEN, "I am hurt", Param.NONE, 0, 0, 0, 0),
        SELF_HURT(Category.WHEN, "it is hurt", Param.NONE, 0, 0, 0, 0),
        ENEMY_NEAR(Category.WHEN, "a target is within %", Param.NUMBER, 4, 32, 2, 12),
        HEALTH_LOW(Category.WHEN, "its health falls to %", Param.NUMBER, 5, 95, 5, 30),
        OWNER_FAR(Category.WHEN, "I am farther than %", Param.NUMBER, 8, 96, 4, 24),
        // IF
        HEALTH_BELOW(Category.IF, "its health is under %", Param.NUMBER, 5, 95, 5, 50),
        HEALTH_ABOVE(Category.IF, "its health is over %", Param.NUMBER, 5, 95, 5, 50),
        ENEMIES_AT_LEAST(Category.IF, "% or more hostiles near", Param.NUMBER, 1, 12, 1, 3),
        OWNER_HEALTH_BELOW(Category.IF, "my health is under %", Param.NUMBER, 5, 95, 5, 40),
        TARGET_IS(Category.IF, "its target is %", Param.TARGET, 0, 0, 0, 0),
        FIGHTING(Category.IF, "it is fighting", Param.NONE, 0, 0, 0, 0),
        NIGHT(Category.IF, "it is night", Param.NONE, 0, 0, 0, 0),
        DAY(Category.IF, "it is day", Param.NONE, 0, 0, 0, 0),
        // DO
        ATTACK(Category.DO, "attack %", Param.TARGET, 0, 0, 0, 0),
        PRIORITISE(Category.DO, "go for % first", Param.TARGET, 0, 0, 0, 0),
        IGNORE(Category.DO, "never fight %", Param.TARGET, 0, 0, 0, 0),
        USE_MOVE(Category.DO, "use its %", Param.MOVE, 0, 0, 0, 0),
        FLEE(Category.DO, "flee", Param.NONE, 0, 0, 0, 0),
        RETURN(Category.DO, "fly back to me", Param.NONE, 0, 0, 0, 0),
        STAY(Category.DO, "stay here", Param.NONE, 0, 0, 0, 0),
        FOLLOW(Category.DO, "follow me", Param.NONE, 0, 0, 0, 0),
        SHUT_DOWN(Category.DO, "shut down", Param.NONE, 0, 0, 0, 0),
        SELF_DESTRUCT(Category.DO, "self-destruct", Param.NONE, 0, 0, 0, 0);

        public final Category category;
        public final String text;
        public final Param param;
        public final int min, max, step, initial;

        Type(Category category, String text, Param param, int min, int max, int step, int initial) {
            this.category = category;
            this.text = text;
            this.param = param;
            this.min = min;
            this.max = max;
            this.step = step;
            this.initial = initial;
        }

        /** The unit a number reads in. */
        public String unit() {
            return this == ENEMY_NEAR || this == OWNER_FAR ? " blocks" : this == ENEMIES_AT_LEAST ? "" : "%";
        }
    }

    /** One block in a rule. */
    public static final class Block {
        public Type type;
        /** A number, or which target or move. */
        public int value;
        /** A player's name, for a NAMED target. */
        public String text = "";

        public Block(Type type) {
            this.type = type;
            this.value = type.initial;
        }

        public Block copy() {
            Block b = new Block(type);
            b.value = value;
            b.text = text;
            return b;
        }

        public Target target() {
            return Target.values()[MathHelper.clamp(value, 0, Target.values().length - 1)];
        }

        public Move move() {
            return Move.values()[MathHelper.clamp(value, 0, Move.values().length - 1)];
        }

        /** The parameter as it reads. */
        public String paramText() {
            switch (type.param) {
                case NUMBER:
                    return value + type.unit();
                case TARGET:
                    return target() == Target.NAMED ? "player " + (text.isEmpty() ? "?" : text) : target().label;
                case MOVE:
                    return move().label;
                default:
                    return "";
            }
        }

        /** The parameter one step on (or back). */
        public void cycle(int by) {
            switch (type.param) {
                case NUMBER:
                    value = MathHelper.clamp(value + by * type.step, type.min, type.max);
                    break;
                case TARGET:
                    value = Math.floorMod(value + by, Target.values().length);
                    break;
                case MOVE:
                    value = Math.floorMod(value + by, Move.values().length);
                    break;
                default:
                    break;
            }
        }

        NBTTagCompound save() {
            NBTTagCompound t = new NBTTagCompound();
            t.setString("T", type.name());
            t.setInteger("V", value);
            if (!text.isEmpty()) {
                t.setString("S", text);
            }
            return t;
        }

        static Block load(NBTTagCompound t) {
            Type type;
            try {
                type = Type.valueOf(t.getString("T"));
            } catch (IllegalArgumentException e) {
                return null;
            }
            Block b = new Block(type);
            b.value = t.getInteger("V");
            b.text = t.getString("S");
            return b;
        }
    }

    /** One rule: WHEN, any IFs, and its DOs. */
    public static final class Rule {
        public Block when;
        public final List<Block> ifs = new ArrayList<>();
        public final List<Block> dos = new ArrayList<>();

        public Rule(Block when) {
            this.when = when;
        }

        public Rule copy() {
            Rule r = new Rule(when.copy());
            ifs.forEach(b -> r.ifs.add(b.copy()));
            dos.forEach(b -> r.dos.add(b.copy()));
            return r;
        }

        /** Its blocks, top to bottom. */
        public List<Block> blocks() {
            List<Block> out = new ArrayList<>();
            out.add(when);
            out.addAll(ifs);
            out.addAll(dos);
            return out;
        }
    }

    public static final int MAX_RULES = 24, MAX_BLOCKS = 6;

    public final List<Rule> rules = new ArrayList<>();
    public String name = "";

    public SynthProgram copy() {
        SynthProgram p = new SynthProgram();
        p.name = name;
        rules.forEach(r -> p.rules.add(r.copy()));
        return p;
    }

    public boolean isEmpty() {
        return rules.isEmpty();
    }

    public NBTTagCompound save() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Name", name);
        NBTTagList list = new NBTTagList();
        for (Rule r : rules) {
            NBTTagCompound rt = new NBTTagCompound();
            rt.setTag("When", r.when.save());
            NBTTagList ifs = new NBTTagList(), dos = new NBTTagList();
            r.ifs.forEach(b -> ifs.appendTag(b.save()));
            r.dos.forEach(b -> dos.appendTag(b.save()));
            rt.setTag("If", ifs);
            rt.setTag("Do", dos);
            list.appendTag(rt);
        }
        tag.setTag("Rules", list);
        return tag;
    }

    /** A program read back, with anything unknown or out of place dropped, and no more than it may hold. */
    public static SynthProgram load(NBTTagCompound tag) {
        SynthProgram p = new SynthProgram();
        p.name = tag.getString("Name");
        if (p.name.length() > 24) {
            p.name = p.name.substring(0, 24);
        }
        NBTTagList list = tag.getTagList("Rules", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < Math.min(list.tagCount(), MAX_RULES); i++) {
            NBTTagCompound rt = list.getCompoundTagAt(i);
            Block when = Block.load(rt.getCompoundTag("When"));
            if (when == null || when.type.category != Category.WHEN) {
                continue;
            }
            Rule r = new Rule(when);
            r.ifs.addAll(read(rt.getTagList("If", Constants.NBT.TAG_COMPOUND), Category.IF));
            r.dos.addAll(read(rt.getTagList("Do", Constants.NBT.TAG_COMPOUND), Category.DO));
            p.rules.add(r);
        }
        return p;
    }

    private static List<Block> read(NBTTagList list, Category category) {
        List<Block> out = new ArrayList<>();
        for (int i = 0; i < Math.min(list.tagCount(), MAX_BLOCKS); i++) {
            Block b = Block.load(list.getCompoundTagAt(i));
            if (b != null && b.type.category == category) {
                if (b.text.length() > 16) {
                    b.text = b.text.substring(0, 16);
                }
                b.cycle(0);
                out.add(b);
            }
        }
        return out;
    }

    /** A program to start from: defend me, keep out of trouble at low health, come back if left behind. */
    public static SynthProgram example() {
        SynthProgram p = new SynthProgram();
        p.name = "Bodyguard";
        Rule guard = new Rule(new Block(Type.OWNER_HURT));
        Block attack = new Block(Type.ATTACK);
        attack.value = Target.OWNER_ATTACKER.ordinal();
        guard.dos.add(attack);
        p.rules.add(guard);
        Rule low = new Rule(new Block(Type.HEALTH_LOW));
        low.dos.add(new Block(Type.FLEE));
        p.rules.add(low);
        Rule far = new Rule(new Block(Type.OWNER_FAR));
        far.dos.add(new Block(Type.RETURN));
        p.rules.add(far);
        return p;
    }
}
