package ph.kanta.reborn.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable album snapshot; the repository owns the single active source id. */
public final class MusicSource {
  public static final String DEFAULT = "DEFAULT";
  public enum SourceType { DEFAULT, FOLDER, INDIVIDUAL }

  public final String id, name;
  public final SourceType sourceType;
  public final List<Song> tracks;
  public final boolean isActive;

  public MusicSource(String id, String name, SourceType sourceType, List<Song> tracks,
      boolean isActive) {
    this.id = id;
    this.name = name;
    this.sourceType = sourceType;
    this.tracks = Collections.unmodifiableList(new ArrayList<>(tracks));
    this.isActive = isActive;
  }
}
