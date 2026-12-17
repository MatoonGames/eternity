package com.matoon.eternity.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/**
 * The Living Tribunal's attacks, Master Order's and Lord Chaos's, Adam Warlock's, and the Champion of the
 * Universe's, for everyone who can see them.
 */
public class MsgTribunalFx implements IMessage {

    /** A golden sigil of judgement burns onto the floor at (x,y,z). a = radius, time = ticks until it strikes. */
    public static final byte SIGIL = 0;
    /** His fist comes down at (x,y,z). a = reach of the blow. */
    public static final byte GAVEL = 1;
    /** The light of his eyes, from (x,y,z) to (a,b,c), for this instant. id = tenths of a block between the two beams. */
    public static final byte GAZE = 2;
    /** Lightning from the void in his chest, from (x,y,z) to (a,b,c). */
    public static final byte BOLT = 3;
    /** He is being drawn into the Regulator: light streams from (x,y,z) to the hand of entity {@link #id}. */
    public static final byte ABSORB = 4;
    /** He falls to his knees at (x,y,z). */
    public static final byte FALL = 5;
    /** He rises again, healed, at (x,y,z). id = the ascension he rises to. */
    public static final byte RISE = 6;
    /** A great scale-pan of light comes down on (x,y,z). a = radius, time = ticks until it lands. */
    public static final byte PAN = 7;
    /** A cage of light closes around (x,y,z). a = radius, time = ticks until it bursts. */
    public static final byte CAGE = 8;
    /** The floor at (x,y,z) opens onto the void. a = radius, time = how long it stays open. */
    public static final byte VOID = 9;
    /** Golden blades circle (x,y,z) and close in. a = radius, time = ticks until they meet. */
    public static final byte BLADES = 10;
    /** A pillar of light erupts at (x,y,z). a = height. */
    public static final byte PILLAR = 11;
    /** A ring of light races out across the floor from (x,y,z). a = how far it goes, time = ticks it takes. */
    public static final byte NOVA = 12;
    /** A wall of light sweeps from z to c, along the floor at y, leaving a gap at x. time = ticks it takes. */
    public static final byte SWEEP = 13;
    /** A ghost of him appears at (x,y,z) facing a degrees, and brings his fist down. time = how long it lasts. */
    public static final byte ECHO = 14;
    /** Crushing weight bears down on everything around (x,y,z). a = radius, time = how long. */
    public static final byte GRAVITY = 15;
    /** Lord Chaos: a patch of the world at (x,y,z) flickers onto deep space, then bursts. a = radius, time = ticks until it bursts. */
    public static final byte CHAOS_BURST = 16;
    /** Lord Chaos inhales: space streams from around (x,y,z) into his maw at (a,b,c). time = how long. */
    public static final byte CHAOS_MAW = 17;
    /** Lord Chaos flings something from (x,y,z) to (a,b,c). */
    public static final byte CHAOS_SCATTER = 18;
    /** Master Order lays down an edict for everyone at the junction. id = which (0 stand still, 1 do not strike, 2 look upon me), time = how long it holds. */
    public static final byte ORDER_EDICT = 19;
    /** A straight golden bolt of punishment falls on (x,y,z), for breaking his edict. */
    public static final byte ORDER_BOLT = 20;
    /** A five-by-five grid of golden tiles around (x,y,z), a blocks across each; id = which tiles are lit, one bit each. time = ticks until they erupt. */
    public static final byte ORDER_TILES = 21;
    /** The lit tiles of a grid erupt. Same fields as ORDER_TILES. */
    public static final byte ORDER_ERUPT = 22;
    /** A golden line is drawn across the floor from (x,y,z) to (a,b,c); everything is pulled toward it. time = how long. */
    public static final byte ORDER_LINE = 23;
    /** A beam of judgement runs the length of the line from (x,y,z) to (a,b,c). */
    public static final byte ORDER_BEAM = 24;
    /** Lord Chaos rolls two vast dice, landing at (x,y,z). id = the two faces, as tens and units. time = how long they tumble. */
    public static final byte CHAOS_DICE = 25;
    /** A star falls from (x,y,z) onto (a,b,c). time = how long it falls. */
    public static final byte CHAOS_STAR = 26;
    /** A little rift of deep space wanders at (x,y,z), a across. Sent every couple of ticks while it lives. */
    public static final byte CHAOS_WANDER = 27;
    /** Chaos's beam of deep space, from his maw at (x,y,z) to (a,b,c), for this instant. */
    public static final byte CHAOS_BEAM = 28;
    /** One of the In-Betweener's paradoxes takes hold at (x,y,z): two rings, one white and one black, turning through each other. a = radius. */
    public static final byte PARADOX = 29;

    // Adam Warlock. Everything from WARLOCK_BOOM on is his.
    /** He breaks the sound barrier at (x,y,z), leaving along (a,b,c). time = how long the ring lasts. */
    public static final byte WARLOCK_BOOM = 30;
    /** A blow lands at (x,y,z), driving along (a,b,c). id = who it struck (-1 for nobody), time = 0 a jab, 1 a big hit, 2 a hammer. */
    public static final byte WARLOCK_IMPACT = 31;
    /** He stops dead in the air at (x,y,z), and the air keeps going. a = how far the ring goes. */
    public static final byte WARLOCK_LAND = 32;
    /** Sparks of power stream into (x,y,z) from a around, on entity {@link #id}, for time ticks. */
    public static final byte WARLOCK_CHARGE = 33;
    /** A bolt of quantum energy leaves (x,y,z) at (a,b,c) blocks a tick. id = the bolt, time = how long it can fly. */
    public static final byte WARLOCK_BOLT = 34;
    /** Bolt {@link #id} bursts at (x,y,z), a across. */
    public static final byte WARLOCK_BURST = 35;
    /** His beam, from his palms at (x,y,z) to (a,b,c), for this instant. id = the tick it is in, for the spiral. */
    public static final byte WARLOCK_BEAM = 36;
    /** A ring of gold on the ground at (x,y,z), a across: where he will land, in time ticks. */
    public static final byte WARLOCK_MARK = 37;
    /** He lands at (x,y,z), fists first. a = how far the ground shakes. */
    public static final byte WARLOCK_SLAM = 38;
    /** He is gone from (x,y,z) and at (a,b,c) in the same instant. */
    public static final byte WARLOCK_BLINK = 39;
    /** His cocoon hatches at (x,y,z). a = how far it throws its light; id = him. */
    public static final byte WARLOCK_EMERGE = 40;
    /** His cocoon is broken open at (x,y,z) before it was ready. */
    public static final byte WARLOCK_SHATTER = 41;

    // The Champion of the Universe. Everything from CHAMPION_IMPACT on is his.
    /** A blow lands at (x,y,z), driving along (a,b,c). id = who it struck (-1 for nobody), time = 0 a jab, 1 a big hit, 2 a haymaker. */
    /** Added to the kind of a Champion's impact or guard flash when he has no stone: drawn without its purple. */
    public static final int PLAIN = 10;
    public static final byte CHAMPION_IMPACT = 42;
    /** A blow of yours meets his guard at (x,y,z), facing along (a,b,c). time = 0 blocked, 1 slipped, 2 parried. */
    public static final byte CHAMPION_GUARD = 43;
    /** Shockwave rings race out across the ground from (x,y,z). a = how far, time = ticks; id = how many rings. */
    public static final byte CHAMPION_QUAKE = 44;
    /** The ground cracks open at (x,y,z) toward (a,b,c). time = how long the cracks glow; id = a seed. */
    public static final byte CHAMPION_CRACK = 45;
    /** He roars at (x,y,z): a ring of distorted air, a = how far. id = him. */
    public static final byte CHAMPION_ROAR = 46;
    /** He leaves the ground at (x,y,z) for (a,b,c): dust kicked up, and a ring where he jumped. time = how long he flies. */
    public static final byte CHAMPION_LEAP = 47;
    /** Purple arcs crawl from the stone in his brow, entity {@link #id}, for time ticks. a = how wild, 0 to 1. */
    public static final byte CHAMPION_ARCS = 48;
    /** Planet Breaker: his fists come down at (x,y,z). a = how far the world breaks. */
    public static final byte CHAMPION_BREAK = 49;
    /** A ring of purple marks the ground at (x,y,z), a across: where he will land, in time ticks. */
    public static final byte CHAMPION_MARK = 50;
    /** The stone's light flies from his brow at (x,y,z) to the hand of entity {@link #id}. */
    public static final byte CHAMPION_STONE = 51;
    /** Rocket entity {@link #id} fires its engine, for time ticks. a = 0 idling, 1 lifting off. */
    public static final byte CHAMPION_EXHAUST = 52;
    /** He shoulder-charges from (x,y,z) along (a,b,c): dust and a bow wave of air. time = how long. */
    public static final byte CHAMPION_RUSH = 53;
    /** Tamarata's state, for whoever is there: id = 1 if it is broken, 0 if it is whole. */
    public static final byte CHAMPION_WORLD = 54;

    // Odin's Vault: its guards, the Destroyer, the Casket of Ancient Winters. Everything from VAULT_STATE on is the vault's.
    /** What stands where in the vault, for whoever is there: id = 1 if the Casket is on its pedestal. */
    public static final byte VAULT_STATE = 55;
    /** The Destroyer wakes in its niche: entity {@link #id}. */
    public static final byte DESTROYER_WAKE = 56;
    /** The Destroyer's foot comes down at (x,y,z). a = how hard, 0 to 1. */
    public static final byte DESTROYER_STEP = 57;
    /** A blow lands at (x,y,z), driving along (a,b,c). id = who it struck (-1 for nobody), time = 0 a punch, 1 a backhand, 2 both fists. */
    public static final byte DESTROYER_IMPACT = 58;
    /** Its fists come down at (x,y,z): rings of force race out across the floor. a = how far, time = ticks. */
    public static final byte DESTROYER_QUAKE = 59;
    /** Its face opens and heat gathers in it: entity {@link #id}, for time ticks. */
    public static final byte DESTROYER_CHARGE = 60;
    /** Its ray, from its face at (x,y,z) to (a,b,c), for this instant. id = the tick it is in. */
    public static final byte DESTROYER_RAY = 61;
    /** It falls at (x,y,z): smoke, sparks, the fire in its face going out. id = it. */
    public static final byte DESTROYER_FALL = 62;
    /** A blow meets an Einherjar's shield at (x,y,z), facing along (a,b,c). */
    public static final byte EINHERJAR_BLOCK = 63;
    /** An Einherjar's spear strikes at (x,y,z), driving along (a,b,c). id = who it struck. */
    public static final byte EINHERJAR_HIT = 64;
    /** The Casket's winter pours out from (x,y,z) along (a,b,c), for time ticks. id = 0 a gale ahead, 1 a burst all round a blocks. */
    public static final byte CASKET_WINTER = 65;
    /** Entity {@link #id} is frozen in ice for time ticks. */
    public static final byte CASKET_FREEZE = 66;
    /**
     * The Infinity Stones in the Destroyer Armor. id = the stones, one bit each; time = {@link com.matoon.eternity.entity.ArmorPowers} FX kind.
     * FX_RAY: their light along its ray from (x,y,z) to (a,b,c).
     */
    public static final byte DESTROYER_STONE = 67;
    /**
     * The Destroyer Armor (entity {@link #id}) hurt: a blow landing at (x,y,z), (a,b,c) the way its shards fly, time = how
     * hard, in hundredths of a twentieth of its integrity.
     */
    public static final byte DESTROYER_WOUND = 68;
    /** The Destroyer Armor imploding, its core breached: a = its size; id = the armour. */
    public static final byte DESTROYER_IMPLODE = 69;

    // The Magus, and what he does in the Sovereign. Everything from MAGUS_IMPACT on is his.
    /** One of his blows lands at (x,y,z), driving along (a,b,c). id = who it struck (-1 for nobody), time = 0 light, 1 heavy, 2 ruinous. */
    public static final byte MAGUS_IMPACT = 70;
    /** His hold on someone: arcs from entity {@link #id}'s raised hand into entity (int) a, for time ticks. */
    public static final byte MAGUS_GRASP = 71;
    /** A soul going up out of a body at (x,y,z), over time ticks. */
    public static final byte MAGUS_SOUL = 72;
    /** The roof coming off over (x,y,z), a across, over time ticks. */
    public static final byte MAGUS_BREACH = 73;
    /**
     * One of his shards of thought at (x,y,z): hung there, aimed along (a,b,c) (tiny), or loosed along it (its velocity,
     * per tick). id = the shard; sent again, the same shard is loosed. time = how long it lasts.
     */
    public static final byte MAGUS_SHARD = 74;
    /** Shard id breaking at (x,y,z): a = how big. */
    public static final byte MAGUS_SHATTER = 75;
    /** What he holds, gathering at entity id: a = how wide, b = how high off his feet, c = how far in front; time ticks. */
    public static final byte MAGUS_GATHER = 76;
    /** A sphere of the Power Stone's light thrown from (x,y,z) along (a,b,c) per tick; id = the sphere, time = how long. */
    public static final byte MAGUS_ORB = 77;
    /** Sphere id bursting at (x,y,z), a across. */
    public static final byte MAGUS_NOVA = 78;
    /** Where he will come down, marked on the ground at (x,y,z), a across, for time ticks. */
    public static final byte MAGUS_MARK = 79;
    /** He has come down: the ground at (x,y,z) breaking open, a across. */
    public static final byte MAGUS_SLAM = 80;

    // Odin, and the Bifrost. Everything from ODIN_BIFROST on is his (see client/OdinClient).
    /** The Bifrost: a column of it from the sky down to (x,y,z), a across; b 1 coming down, -1 going back up; time ticks. */
    public static final byte ODIN_BIFROST = 81;
    /** The Bifrost's seal burned into the ground at (x,y,z), a across, for time ticks. */
    public static final byte ODIN_SEAL = 82;
    /** Things go dark round him: a = how dark (0 to 1), b = over how many ticks, c = the music (0 none, 1 Prisms, 2 his). */
    public static final byte ODIN_DARK = 83;
    /** Gungnir in flight at (x,y,z), moving (a,b,c) a tick: sent every tick it flies. id = the throw; time 1 going back to his hand. */
    public static final byte ODIN_SPEAR = 84;
    /** Gungnir striking at (x,y,z): a = how big. id = the throw. */
    public static final byte ODIN_SPEAR_HIT = 85;
    /** The Odinforce let go into the ground at (x,y,z): a ring of it out to a across, over time ticks. */
    public static final byte ODIN_RING = 86;
    /** Where the Bifrost will strike, marked at (x,y,z), a across, striking after time ticks. */
    public static final byte ODIN_MARK = 87;
    /** A narrow strike of the Bifrost down onto (x,y,z), a across. */
    public static final byte ODIN_STRIKE = 88;
    /** One of his ravens at (x,y,z), flying (a,b,c) a tick: sent every tick. id = the raven; time 1 when it strikes. */
    public static final byte ODIN_RAVEN = 89;
    /** Sleipnir's hooves coming down at (x,y,z): the ground breaking, a across. */
    public static final byte ODIN_STOMP = 90;
    /** The Odinforce gathering at Gungnir's blade, on entity id, for time ticks. */
    public static final byte ODIN_GATHER = 91;
    /** A flare: blinding white at (x,y,z) and a streak of light across it, a big. */
    public static final byte ODIN_FLARE = 92;
    /** The sky opening above (x,y,z): a vortex of cloud and light b blocks up, a across, over time ticks. */
    public static final byte ODIN_VORTEX = 93;
    /** A thread of gold from entity (int) a, or from (x,y,z) if a is -1, to entity id: drawn to his hand, over time ticks. */
    public static final byte ODIN_PULL = 94;
    /** Entity id coming apart into dust and embers, over time ticks. */
    public static final byte ODIN_DUST = 95;

    // Synthezoids. Everything from SYNTH_CHARGE on is theirs. A colour is packed as {@code com.matoon.eternity.client.SynthClient}'s palette index.
    /** Streaks of light converge on synthezoid id's brow (b = 0), chest (1) or palms (2), a around, for time ticks. */
    public static final byte SYNTH_CHARGE = 96;
    /** Synthezoid (or a player living in one) id's beam, from (x,y,z) to (a,b,c), for this instant. time = the tick it is in, plus UNSTABLE for the Power Stone's. */
    public static final byte SYNTH_BEAM = 97;
    /** A blow lands at (x,y,z), driving along (a,b,c). id = who it struck (-1 nobody); time = kind (0 jab, 1 big, 2 hammer) + 16 * colour. */
    public static final byte SYNTH_IMPACT = 98;
    /** Synthezoid id passes through everything from (x,y,z) to (a,b,c), out of phase. */
    public static final byte SYNTH_PHASE = 99;
    /** Synthezoid id comes back into phase at (x,y,z): a shock of light. */
    public static final byte SYNTH_SOLID = 100;
    /** Where synthezoid id will fall: a ring on the ground at (x,y,z), a across, for time ticks. */
    public static final byte SYNTH_MARK = 101;
    /** Synthezoid id lands at (x,y,z), heavier than anything its size should be. a = how far the ground shakes. */
    public static final byte SYNTH_SLAM = 102;
    /** A blast leaves a palm at (x,y,z) at (a,b,c) blocks a tick. id = bolt * 16 + colour, time = how long it can fly. */
    public static final byte SYNTH_BOLT = 103;
    /** Bolt id / 16 bursts at (x,y,z), a across. id = bolt * 16 + colour. */
    public static final byte SYNTH_BURST = 104;
    /** Synthezoid id tears off from (x,y,z) along (a,b,c): rings of shocked air. */
    public static final byte SYNTH_BOOM = 105;
    /** Synthezoid id makes itself dense: the air round it ripples and sinks, a across. */
    public static final byte SYNTH_DENSITY = 106;
    /** Synthezoid id puts on (a = 1) or drops (0) its human projection: a scan of light over it, from (x,y,z). */
    public static final byte SYNTH_PROJECT = 107;
    /** Synthezoid id holds entity (int) a in its stone's power (b = the stone's ordinal) for up to time ticks; (x,y,z) where. */
    public static final byte SYNTH_GRIP = 108;
    /** Synthezoid id lets go of the Power Stone at (x,y,z): a sphere of it, a across. */
    public static final byte SYNTH_NOVA = 109;
    /** A Space Stone portal opens at (x,y,z), facing along (a,b,c), for time ticks. id = the synthezoid. */
    public static final byte SYNTH_PORTAL = 110;
    /** On SYNTH_BEAM's time: the beam is the Power Stone's, unstable. */
    public static final int UNSTABLE = 1 << 12;

    public byte type;
    public double x, y, z;
    public double a, b, c;
    public int id;
    public int time;

    public MsgTribunalFx() {
    }

    public MsgTribunalFx(byte type, double x, double y, double z, double a, double b, double c, int id, int time) {
        this.type = type;
        this.x = x;
        this.y = y;
        this.z = z;
        this.a = a;
        this.b = b;
        this.c = c;
        this.id = id;
        this.time = time;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        type = buf.readByte();
        x = buf.readDouble();
        y = buf.readDouble();
        z = buf.readDouble();
        a = buf.readDouble();
        b = buf.readDouble();
        c = buf.readDouble();
        id = buf.readInt();
        time = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(type);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeDouble(a);
        buf.writeDouble(b);
        buf.writeDouble(c);
        buf.writeInt(id);
        buf.writeInt(time);
    }
}
