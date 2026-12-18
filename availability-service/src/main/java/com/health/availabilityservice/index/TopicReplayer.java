package com.health.availabilityservice.index;

import java.util.function.Consumer;

// Reads a whole topic from its first message up to where it ends now, and hands each message text to the handler.
// A compacted topic holds the latest message per key, so reading it from the start gives the full current picture.
public interface TopicReplayer {

    void replay(String topic, Consumer<String> handler);
}
