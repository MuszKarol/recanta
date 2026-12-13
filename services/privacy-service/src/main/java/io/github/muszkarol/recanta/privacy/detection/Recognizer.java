package io.github.muszkarol.recanta.privacy.detection;

import java.util.List;

public interface Recognizer {

    List<PiiFinding> analyze(String text, String language);
}
