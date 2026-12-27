package melonslise.locks.common.init;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import melonslise.locks.Locks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import org.junit.jupiter.api.Test;

/**
 * Locks sounds must never be broadcast across the world. ServerLevel#playSeededSound passes
 * sound.getRange(volume) to PlayerList#broadcast as the radius, so a fixed-range event with a
 * small range caps who receives the packet regardless of playback volume; sounds.json supplies
 * the client-side attenuation so the sound fades out before reaching that cap.
 */
public class LocksSoundEventsTest
{
	@Test
	void fixedRangeDoesNotScaleWithVolume()
	{
		SoundEvent event = SoundEvent.createFixedRangeEvent(
			ResourceLocation.fromNamespaceAndPath(Locks.ID, "lock.open"), LocksSoundEvents.LOCK_SOUND_RANGE);
		assertEquals(8f, LocksSoundEvents.LOCK_SOUND_RANGE, "range must stay local to the lock");
		for(float volume : new float[] { 0.25f, 1f, 4f })
			assertEquals(LocksSoundEvents.LOCK_SOUND_RANGE, event.getRange(volume),
				"playback volume must not widen the broadcast radius (volume " + volume + ")");

		// The legacy variable-range event this replaces scales its radius above volume 1.
		SoundEvent legacy = SoundEvent.createVariableRangeEvent(event.getLocation());
		assertTrue(legacy.getRange(4f) > LocksSoundEvents.LOCK_SOUND_RANGE,
			"the regression guard must be sensitive to reverting to variable range");
	}

	@Test
	void everySoundAttenuatesWithinBroadcastRadius() throws Exception
	{
		JsonObject root;
		try(InputStream in = getClass().getResourceAsStream("/assets/locks/sounds.json"))
		{
			assertNotNull(in, "sounds.json must be on the test classpath");
			root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}

		Set<String> events = Set.of("key_ring", "lock.close", "lock.open", "lock.rattle", "pin.fail", "pin.match", "shock");
		assertEquals(events, root.keySet(), "every registered sound event needs a definition");

		for(String name : events)
		{
			JsonArray sounds = root.getAsJsonObject(name).getAsJsonArray("sounds");
			assertTrue(sounds.size() > 0, name + " must define at least one sound file");
			for(int i = 0; i < sounds.size(); ++i)
			{
				JsonObject sound = sounds.get(i).getAsJsonObject();
				assertTrue(sound.has("attenuation_distance"), name + " sound " + i + " needs explicit attenuation");
				int distance = sound.get("attenuation_distance").getAsInt();
				assertTrue(distance > 0 && distance <= LocksSoundEvents.LOCK_SOUND_RANGE,
					name + " sound " + i + " attenuation_distance " + distance + " must fade out within the broadcast radius");
			}
		}
	}
}
