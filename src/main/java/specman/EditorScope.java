package specman;

/**
 * Auto-closeable scope returned by {@link EditorContext#use(EditorI)}.
 * Restores the previous scoped editor when closed.
 */
@FunctionalInterface
public interface EditorScope extends AutoCloseable {
  @Override
  void close();
}
