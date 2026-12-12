# The daemon is started by name through app_process, so R8 must keep its entry point.
-keep class io.github.alokdebnath.parlo.recorder.daemon.RecorderDaemon {
    public static void main(java.lang.String[]);
}
# ShellContext overrides framework methods that the audio framework calls by name.
-keep class io.github.alokdebnath.parlo.recorder.daemon.ShellContext { *; }
