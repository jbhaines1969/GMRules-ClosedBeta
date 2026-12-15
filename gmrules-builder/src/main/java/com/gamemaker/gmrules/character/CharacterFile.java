/*
 FILE CONTRACT (Non-Null):
 - Do not introduce null live fields or null checks outside serialization migration.
 - Represent empty values with empty strings, collections, and sentinel elements.
*/
// NONNULL_CONTRACT

package com.gamemaker.gmrules.character;

import com.gamemaker.gmrules.AtomicElements.Attribute;
import com.gamemaker.gmrules.CharacterElements.Background;
import com.gamemaker.gmrules.CharacterElements.CharacterClass;
import com.gamemaker.gmrules.CharacterElements.Race;
import com.gamemaker.gmrules.CharacterElements.Skill;
import com.gamemaker.gmrules.GMRCharacter;
import com.gamemaker.gmrules.Game;
import com.gamemaker.gmrules.GameElements.Armor;
import com.gamemaker.gmrules.GameElements.Currency;
import com.gamemaker.gmrules.GameElements.Equipment;
import com.gamemaker.gmrules.GameElements.Spell;
import com.gamemaker.gmrules.GameElements.Weapon;
import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Persistence wrapper for the core-owned {@link GMRCharacter}. */
public class CharacterFile implements Serializable {

    private static final long serialVersionUID = 1L;

    private GMRCharacter character = new GMRCharacter();

    public CharacterFile() {
    }

    public CharacterFile(GMRCharacter character) {
        this.character = Objects.requireNonNullElseGet(character, GMRCharacter::new);
    }

    public static CharacterFile fromDraft(Game game, CharacterDraft draft) {
        return new CharacterFileBuilder().build(game, draft);
    }

    public GMRCharacter getCharacter() { return character; }
    public String getCharacterId() { return character.getId(); }
    public String getCharacterName() { return character.getName(); }
    public String getSourceGameId() { return character.getSourceGameId(); }
    public String getSourceGameHash() { return character.getSourceGameHash(); }
    public String getSourceGameName() { return character.getSourceGameName(); }
    public String getSourceGameVersion() { return character.getSourceGameVersion(); }
    public Map<String, String> getRuleModeSelections() { return character.getRuleModeSelections(); }
    public Map<String, String> getCategoryPointSlotAssignments() { return character.getCategoryPointSlotAssignments(); }
    public Race getRace() { return character.getRace(); }
    public Background getBackground() { return character.getBackground(); }
    public CharacterClass getCharacterClass() { return character.getCharacterClass(); }
    public Map<Attribute, Integer> getAttributeScores() { return character.getAttributeScores(); }
    public Map<Skill, Integer> getRacialSkills() { return character.getRacialSkills(); }
    public List<String> getRacialTraitNames() { return character.getRacialTraitNames(); }
    public Map<Skill, Integer> getBackgroundSkills() { return character.getBackgroundSkills(); }
    public Map<Skill, Integer> getClassSkills() { return character.getClassSkills(); }
    public Map<Skill, Integer> getSelectedSkills() { return character.getSelectedSkills(); }
    public List<Spell> getSelectedSpells() { return character.getSelectedSpells(); }
    public List<Weapon> getSelectedWeapons() { return character.getSelectedWeapons(); }
    public List<Armor> getSelectedArmor() { return character.getSelectedArmor(); }
    public List<Equipment> getSelectedEquipment() { return character.getSelectedEquipment(); }
    public int getStartingMoneyAmount() { return character.getStartingMoneyAmount(); }
    public Currency getStartingMoneyCurrency() { return character.getStartingMoneyCurrency(); }
    public int getResolvedArmorClass() { return character.getResolvedArmorClass(); }
    public int getDiceSubstitutionsUsed() { return character.getDiceSubstitutionsUsed(); }
    public Map<String, Integer> getRollAdjustmentUses() { return character.getRollAdjustmentUses(); }
    public Map<String, Integer> getRollAdjustmentResourceSpent() { return character.getRollAdjustmentResourceSpent(); }
}
