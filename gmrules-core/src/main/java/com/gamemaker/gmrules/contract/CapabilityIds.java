// NONNULL_CONTRACT

package com.gamemaker.gmrules.contract;

/**
 * Stable identifiers for the capabilities a consumer can ask about.
 *
 * <p>An identifier names a published operation, never a source system. Adding a
 * domain adds an identifier here and a status in {@link GameContract}.</p>
 */
public final class CapabilityIds {

    private CapabilityIds() {
    }

    /** Game catalog can be read through the published accessors. */
    public static final String CATALOG = "game.catalog";

    /** Core supplies dice from its own source, or from one the caller injects. */
    public static final String RANDOM_DICE = "random.dice";

    /** Core generates Attribute values from the Game's declared generation type. */
    public static final String ATTRIBUTE_GENERATION = "char.attribute-generation";

    /** Core names the legal Character Classes and the reason for each refusal. */
    public static final String CLASS_SELECTION = "char.class-selection";

    /** Core runs the Class and Skill choices as recorded decisions. */
    public static final String CLASS_SKILL_SESSION = "char.class-skill-session";

    /** Core computes the Skill-point budget and refuses an illegal spend. */
    public static final String SKILL_POINTS = "char.skill-points";

    /** Core drives a character-creation session, asking the consumer for choices. */
    public static final String CREATION_SESSION = "char.creation-session";

    /** Core validates and finalises a complete character. */
    public static final String CHARACTER_FINALISATION = "char.finalisation";

    /** Core generates an attack value from the Game's attack configuration. */
    public static final String ATTACK_GENERATION = "combat.attack-generation";

    /** Core reduces generated values and classifies the attack outcome. */
    public static final String ATTACK_RESOLUTION = "combat.attack-resolution";

    /** Core applies damage in observable stages through to harm and defeat. */
    public static final String DAMAGE_RESOLUTION = "combat.damage";

    /** Core runs a combat session: order, turns, actions, end condition. */
    public static final String COMBAT_SESSION = "combat.session";

    /** Core decides initiative and turn order. */
    public static final String INITIATIVE = "combat.initiative";

    /** Core executes saving throws. */
    public static final String SAVES = "combat.saves";

    /** Core advances a character's level. */
    public static final String LEVELING = "char.leveling";

    /** Core computes an armour-class style defense value. */
    public static final String ARMOR_CLASS = "combat.armor-class";

    /** Core asks decisions, accepts answers, revises state, and finalises. */
    public static final String SESSION_DECISIONS = "session.decisions";

    /** Core keeps contributions with provenance, revision, and retraction. */
    public static final String SESSION_CONTRIBUTIONS = "session.contributions";

    /** Core records every die result, or replays a recorded run exactly. */
    public static final String RANDOM_REPLAY = "random.replay";

    /** Core saves an in-progress session and resumes it on the same Game version. */
    public static final String SESSION_PERSISTENCE = "session.persistence";
}
