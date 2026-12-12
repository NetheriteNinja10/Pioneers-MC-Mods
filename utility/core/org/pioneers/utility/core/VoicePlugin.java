package org.pioneers.utility.core;

import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;

/** Loaded only by Simple Voice Chat, through the "voicechat" entry point; it feeds the visualizer. */
public final class VoicePlugin implements VoicechatPlugin {
    @Override
    public String getPluginId() {
        return "pioneers_utility";
    }

    @Override
    public void registerEvents(EventRegistration events) {
        events.registerEvent(ClientReceiveSoundEvent.EntitySound.class,
                e -> Voice.heard(e.getId(), e.isWhispering(), e.getDistance(), e.getRawAudio()));
        events.registerEvent(ClientReceiveSoundEvent.LocationalSound.class,
                e -> Voice.heard(e.getId(), false, e.getDistance(), e.getRawAudio()));
        events.registerEvent(ClientReceiveSoundEvent.StaticSound.class,
                e -> Voice.heard(e.getId(), false, 0, e.getRawAudio()));
        events.registerEvent(ClientSoundEvent.class, e -> {
            String id = Voice.self.get();
            if (id != null && id.length() == 32) {
                java.util.UUID own = new java.util.UUID(Long.parseUnsignedLong(id.substring(0, 16), 16),
                        Long.parseUnsignedLong(id.substring(16), 16));
                Voice.heard(own, e.isWhispering(), 0, e.getRawAudio());
            }
        });
    }
}
