package com.matoon.eternity;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = Eternity.MODID)
public final class EternitySounds {

    private static final List<SoundEvent> ALL = new ArrayList<>();

    // Ambient beds: stereo, played non-positionally.
    public static final SoundEvent AMBIENT_DRONE = create("ambient.drone");
    public static final SoundEvent AMBIENT_WIND = create("ambient.wind");
    public static final SoundEvent AMBIENT_ABYSS = create("ambient.abyss");
    public static final SoundEvent AMBIENT_ENCOUNTER = create("ambient.encounter");
    public static final SoundEvent AMBIENT_RUMBLE = create("ambient.rumble");

    // Carried on the wind: mono, pre-filtered to sound far away.
    public static final SoundEvent FAR_CHAINS = create("far.chains");
    public static final SoundEvent FAR_GROAN = create("far.groan");
    public static final SoundEvent FAR_HORN = create("far.horn");
    public static final SoundEvent FAR_REVERSE = create("far.reverse");
    public static final SoundEvent FAR_NOISE = create("far.noise");
    public static final SoundEvent FAR_RIFT = create("far.rift");

    public static final SoundEvent OMEN_SHIMMER = create("omen.shimmer");
    public static final SoundEvent OMEN_STARE = create("omen.stare");

    public static final SoundEvent RIFT_OPEN = create("rift.open");
    public static final SoundEvent RIFT_LOOP = create("rift.loop");
    public static final SoundEvent RIFT_CLOSE = create("rift.close");
    public static final SoundEvent RIFT_IMPACT = create("rift.impact");

    public static final SoundEvent ENTITY_VOICE = create("entity.voice");
    public static final SoundEvent ENTITY_GLITCH = create("entity.glitch");

    public static final SoundEvent FINALE_DRUMS = create("finale.drums");
    public static final SoundEvent FINALE_AFTERMATH = create("finale.aftermath");

    // The Cosmic Comet. The fly-by is mono; impact and blast are stereo and played non-positionally.
    public static final SoundEvent COMET_FLYBY = create("comet.flyby");
    public static final SoundEvent COMET_IMPACT = create("comet.impact");
    public static final SoundEvent COMET_BLAST = create("comet.blast");

    // The Tesseract's hum, a seamless mono loop played on whoever holds it (see tools/tesseract_hum.sh).
    public static final SoundEvent TESSERACT_HUM = create("tesseract.hum");

    // The Nexus of All Realities: its music, streamed; and the screaming in the abyss beneath it, a stereo loop.
    public static final SoundEvent MUSIC_NEXUS = create("music.nexus");
    public static final SoundEvent NEXUS_ABYSS = create("nexus.abyss");

    // The fights, streamed: Eternity hunting you, then wounded; the Tribunal's trial, his fight, and his later
    // ascensions; Master Order and Lord Chaos; and the void left when the world has ended.
    public static final SoundEvent MUSIC_ETERNITY = create("music.eternity");
    public static final SoundEvent MUSIC_ETERNITY_WOUNDED = create("music.eternity_wounded");
    public static final SoundEvent MUSIC_TRIBUNAL_TRIAL = create("music.tribunal_trial");
    public static final SoundEvent MUSIC_TRIBUNAL = create("music.tribunal");
    public static final SoundEvent MUSIC_TRIBUNAL_ASCENDED = create("music.tribunal_ascended");
    public static final SoundEvent MUSIC_MASTERS = create("music.masters");
    // The Champion of the Universe. No track of his own yet: it borrows a fight track until one is supplied.
    public static final SoundEvent MUSIC_CHAMPION = create("music.champion");
    // The Destroyer. It borrows a fight track too.
    public static final SoundEvent MUSIC_DESTROYER = create("music.destroyer");
    public static final SoundEvent MUSIC_VOID = create("music.void");
    public static final SoundEvent MUSIC_GRANDMASTER = create("music.grandmaster");
    public static final SoundEvent MUSIC_GRANDMASTER_GAME = create("music.grandmaster_game");
    public static final SoundEvent MUSIC_GRANDMASTER_ALONE = create("music.grandmaster_alone");
    /** The Magus's theme, while he is anywhere near. */
    public static final SoundEvent MUSIC_SOVEREIGN = create("music.sovereign");
    /** Under Warlock's going, and the title after it. */
    public static final SoundEvent MUSIC_UPRISING = create("music.uprising");
    /** Odin's: the three-way fight he makes of the Magus's last one. */
    public static final SoundEvent MUSIC_ODIN = create("music.odin");
    /** Before the Bifrost comes down, and after it has taken him away. */
    public static final SoundEvent MUSIC_PRISMS = create("music.prisms");
    /** The Bifrost coming down (stereo: heard everywhere at once, not from a place). */
    public static final SoundEvent ODIN_BIFROST = create("entity.odin.bifrost");
    public static final SoundEvent GRANDMASTER_FRUSTRATED = create("entity.grandmaster.frustrated");

    // The stones' own powers (see com.matoon.eternity.stones): the Time Stone at work, the full gauntlet waking, the snap.
    public static final SoundEvent STONES_TIME = create("stones.time");
    public static final SoundEvent STONES_POWER_UP = create("stones.power_up");
    public static final SoundEvent STONES_SNAP_1 = create("stones.snap1");
    public static final SoundEvent STONES_SNAP_2 = create("stones.snap2");
    public static final SoundEvent STONES_SNAP_3 = create("stones.snap3");

    // The synthezoids' beams (split from one recording: mono, so they carry by distance): a zap for a beam fired, and longer
    // ones for a beam held.
    public static final SoundEvent SYNTH_LASER = create("synthezoid.laser");
    public static final SoundEvent SYNTH_LASER_LONG = create("synthezoid.laser_long");
    // A beam held (tools/BeamLoop.java in the 1.20.1 project, from the same recording): its onset, a seamless loop, its
    // dying away. Played on whoever fires it by the client (SynthClient), so it goes where they go.
    public static final SoundEvent SYNTH_BEAM_START = create("synthezoid.beam_start");
    public static final SoundEvent SYNTH_BEAM_LOOP = create("synthezoid.beam_loop");
    public static final SoundEvent SYNTH_BEAM_END = create("synthezoid.beam_end");
    // The Mind Stone's own ray, held.
    public static final SoundEvent SYNTH_BEAM_MIND_START = create("synthezoid.beam_mind_start");
    public static final SoundEvent SYNTH_BEAM_MIND_LOOP = create("synthezoid.beam_mind_loop");
    public static final SoundEvent SYNTH_BEAM_MIND_END = create("synthezoid.beam_mind_end");

    private EternitySounds() {
    }

    private static SoundEvent create(String name) {
        ResourceLocation id = new ResourceLocation(Eternity.MODID, name);
        SoundEvent event = new SoundEvent(id).setRegistryName(id);
        ALL.add(event);
        return event;
    }

    @SubscribeEvent
    public static void register(RegistryEvent.Register<SoundEvent> event) {
        for (SoundEvent sound : ALL) {
            event.getRegistry().register(sound);
        }
    }
}
