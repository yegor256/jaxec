/*
 * SPDX-FileCopyrightText: Copyright (c) 2023-2026 Yegor Bugayenko
 * SPDX-License-Identifier: MIT
 */
package com.yegor256;

import com.jcabi.log.Logger;
import com.jcabi.log.VerboseProcess;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;

/**
 * Simple Java shell command executor.
 *
 * <p>When you need to run a shell command:</p>
 *
 * <pre><code> String stdout = new Jaxec("ls", "-al", "/tmp")
 *   .withHome("/home/me") // run it in this directory
 *   .withRedirect(false) // don't redirect STDERR to STDOUT
 *   .exec()
 *   .stdout();</code></pre>
 *
 * <p>If the exit code is not equal to zero, a runtime exception will
 * be thrown. Moreover, the STDOUT of the command will be sent to
 * the logging facility. If {@link Jaxec#withRedirect(boolean)} is set to {@code FALSE},
 * only the STDERR will be sent to the log. Be careful about what the
 * command prints to the console, since it will be visible in the
 * log in case of error.</p>
 *
 * <p>The default home directory is the one defined
 * in {@code "user.dir"}. You can change this via
 * the {@link Jaxec#withHome(File)} method (and its overloaded siblings).</p>
 *
 * <p>By default, STDERR is redirected to STDOUT. You can change
 * this by using the {@link Jaxec#withRedirect(boolean)} method.</p>
 *
 * <p>By default, the command may run forever. You can bound it by
 * wall clock with the {@link Jaxec#withTimeout(Duration)} method: when
 * the time is over, the process is killed and a runtime exception
 * is thrown.</p>
 *
 * <p>Objects of this class are immutable, meaning that
 * on every call to one of {@code with()} methods you
 * get a new instance of the class.</p>
 *
 * <p>The output of the shell command is sent to
 * <a href="https://www.slf4j.org/">Slf4j logging facility</a>,
 * which you can redirect to Log4j or any other
 * logging engine. Log events are sent to the
 * {@code com.jcabi.log.VerboseProcess} class.
 * The level for stdout is {@code INFO}, while the level
 * for stderr is {@code WARNING} (the constant of
 * {@code java.util.logging.Level}, which SLF4J spells {@code WARN}).</p>
 *
 * @since 0.0.1
 */
@SuppressWarnings("PMD.TooManyMethods")
public final class Jaxec {

    /**
     * Command line arguments to be executed.
     */
    private final Collection<String> arguments;

    /**
     * Environment variables to pass.
     */
    private final Map<String, String> environment;

    /**
     * The builder of the process that configures the operating system process.
     *
     * @since 0.3.0
     */
    private final ProcessBuilder builder;

    /**
     * Flag indicating whether to check exit code and fail if it's not zero.
     */
    private final boolean check;

    /**
     * Input stream to send to the process as STDIN.
     */
    private final InputStream stdin;

    /**
     * How long to wait for the process before killing it.
     *
     * @since 0.6.0
     */
    private final Duration timeout;

    /**
     * Constructs a new Jaxec with the given command line arguments.
     *
     * @param args The command line arguments (first element is the command, rest are parameters)
     */
    public Jaxec(final String... args) {
        this(Arrays.asList(args));
    }

    /**
     * Constructs a new Jaxec with the given command line arguments.
     * Uses the current working directory as the home directory.
     *
     * @param args The command line arguments as a collection
     */
    public Jaxec(final Collection<String> args) {
        this(args, new File(System.getProperty("user.dir")));
    }

    /**
     * Constructs a new Jaxec with the given arguments and home directory.
     * Exit code checking is enabled by default.
     *
     * @param args The command line arguments
     * @param dir Home directory where the command will be executed
     */
    public Jaxec(final Collection<String> args, final File dir) {
        this(args, dir, true, new ByteArrayInputStream(new byte[] {}));
    }

    /**
     * Constructs a new Jaxec with full configuration.
     *
     * @param args The command line arguments
     * @param dir Home directory where the command will be executed
     * @param chk Check exit code and fail if it's not zero
     * @param input Input stream to be used as STDIN for the process
     */
    public Jaxec(final Collection<String> args, final File dir,
        final boolean chk, final InputStream input) {
        this(new ProcessBuilder().directory(dir), args, chk, input);
    }

    /**
     * Constructs a new Jaxec with a custom process builder.
     *
     * @param pcs Process builder with pre-configured settings
     * @param args The command line arguments
     * @param chk Check exit code and fail if it's not zero
     * @param input Input stream to be used as STDIN for the process
     * @since 0.3.0
     */
    public Jaxec(final ProcessBuilder pcs, final Collection<String> args,
        final boolean chk, final InputStream input) {
        this(pcs, args, chk, input, Collections.emptyMap());
    }

    /**
     * Constructs a new Jaxec with a custom process builder.
     *
     * @param pcs Process builder with pre-configured settings
     * @param args The command line arguments
     * @param chk Check exit code and fail if it's not zero
     * @param input Input stream to be used as STDIN for the process
     * @param env Environment variables to set for the process
     * @since 0.5.0
     */
    public Jaxec(final ProcessBuilder pcs, final Collection<String> args,
        final boolean chk, final InputStream input, final Map<String, String> env) {
        this(pcs, args, chk, input, env, Duration.ofMillis(Long.MAX_VALUE));
    }

    /**
     * Constructs a new Jaxec with a custom process builder.
     *
     * @param pcs Process builder with pre-configured settings
     * @param args The command line arguments
     * @param chk Check exit code and fail if it's not zero
     * @param input Input stream to be used as STDIN for the process
     * @param env Environment variables to set for the process
     * @param span How long to wait for the process before killing it
     * @since 0.6.0
     * @checkstyle ConstructorsCodeFreeCheck (10 lines)
     */
    public Jaxec(final ProcessBuilder pcs, final Collection<String> args,
        final boolean chk, final InputStream input, final Map<String, String> env,
        final Duration span) {
        this.builder = pcs;
        this.arguments = Collections.unmodifiableCollection(args);
        this.check = chk;
        this.stdin = input;
        this.environment = Collections.unmodifiableMap(env);
        this.timeout = span;
    }

    /**
     * Appends additional arguments to the command.
     *
     * @param args The arguments to append to the existing command line
     * @return New Jaxec instance with the appended arguments
     */
    public Jaxec with(final String... args) {
        if (args == null) {
            throw new IllegalArgumentException("The list of arguments can't be NULL");
        }
        return this.with(Arrays.asList(args));
    }

    /**
     * Appends additional arguments to the command.
     *
     * @param args The arguments to append as an iterable collection
     * @return New Jaxec instance with the appended arguments
     */
    public Jaxec with(final Iterable<String> args) {
        if (args == null) {
            throw new IllegalArgumentException("The list of arguments can't be NULL");
        }
        final Collection<String> extra = new ArrayList<>(this.arguments);
        int pos = 0;
        for (final String arg : args) {
            pos += 1;
            if (arg == null) {
                throw new IllegalArgumentException(
                    String.format("The argument no.%d can't be NULL", pos)
                );
            }
            extra.add(arg);
        }
        return new Jaxec(
            this.builder, extra, this.check,
            this.stdin, this.environment, this.timeout
        );
    }

    /**
     * Configures whether to check the exit code of the executed command.
     *
     * @param chk If true, the exit code of the shell command will be checked
     *  and an exception will be thrown if it's not zero
     * @return New Jaxec instance with the specified checking behavior
     */
    public Jaxec withCheck(final boolean chk) {
        return new Jaxec(
            this.builder, this.arguments, chk,
            this.stdin, this.environment, this.timeout
        );
    }

    /**
     * Sets the working directory for command execution.
     *
     * @param dir Home directory as a Path object
     * @return New Jaxec instance with the specified home directory
     */
    public Jaxec withHome(final Path dir) {
        if (dir == null) {
            throw new IllegalArgumentException("The HOME can't be NULL");
        }
        return this.withHome(dir.toFile());
    }

    /**
     * Sets the working directory for command execution.
     *
     * @param dir Home directory as a File object
     * @return New Jaxec instance with the specified home directory
     */
    public Jaxec withHome(final File dir) {
        if (dir == null) {
            throw new IllegalArgumentException("The HOME can't be NULL");
        }
        final ProcessBuilder bdr = new ProcessBuilder();
        bdr.directory(dir);
        bdr.redirectErrorStream(this.builder.redirectErrorStream());
        bdr.redirectOutput(this.builder.redirectOutput());
        bdr.redirectError(this.builder.redirectError());
        bdr.redirectInput(this.builder.redirectInput());
        bdr.environment().putAll(this.builder.environment());
        return new Jaxec(
            bdr, this.arguments, this.check, this.stdin,
            this.environment, this.timeout
        );
    }

    /**
     * Sets the working directory for command execution.
     *
     * @param dir Home directory as a String path
     * @return New Jaxec instance with the specified home directory
     */
    public Jaxec withHome(final String dir) {
        if (dir == null) {
            throw new IllegalArgumentException("The HOME can't be NULL");
        }
        return this.withHome(new File(dir));
    }

    /**
     * Configures whether to redirect STDERR to STDOUT.
     *
     * @param redir True to merge STDERR with STDOUT, false to keep them separate
     * @return New Jaxec instance with the specified redirection setting
     */
    public Jaxec withRedirect(final boolean redir) {
        return new Jaxec(
            this.builder.redirectErrorStream(redir),
            this.arguments, this.check, this.stdin,
            this.environment, this.timeout
        );
    }

    /**
     * Redirects STDOUT to a specified destination.
     *
     * @param pipe The redirect destination (e.g., file, pipe, or discard)
     * @return New Jaxec instance with STDOUT redirected
     * @since 0.3.0
     */
    public Jaxec withStdout(final ProcessBuilder.Redirect pipe) {
        return new Jaxec(
            this.builder.redirectOutput(pipe),
            this.arguments, this.check, this.stdin,
            this.environment, this.timeout
        );
    }

    /**
     * Redirects STDERR to a specified destination.
     *
     * @param pipe The redirect destination (e.g., file, pipe, or discard)
     * @return New Jaxec instance with STDERR redirected
     * @since 0.3.0
     */
    public Jaxec withStderr(final ProcessBuilder.Redirect pipe) {
        return new Jaxec(
            this.builder.redirectError(pipe),
            this.arguments, this.check, this.stdin,
            this.environment, this.timeout
        );
    }

    /**
     * Sets the STDIN content for the process from a string.
     *
     * @param input Text to send to the process's STDIN
     * @return New Jaxec instance with the specified STDIN content
     */
    public Jaxec withStdin(final String input) {
        if (input == null) {
            throw new IllegalArgumentException("The STDIN can't be NULL");
        }
        return this.withStdin(
            new ByteArrayInputStream(
                input.getBytes(StandardCharsets.UTF_8)
            )
        );
    }

    /**
     * Sets the STDIN content for the process from a byte array.
     *
     * @param bytes Binary data to send to the process's STDIN
     * @return New Jaxec instance with the specified STDIN content
     */
    public Jaxec withStdin(final byte[] bytes) {
        if (bytes == null) {
            throw new IllegalArgumentException("The STDIN can't be NULL");
        }
        return this.withStdin(
            new ByteArrayInputStream(bytes)
        );
    }

    /**
     * Sets the STDIN content for the process from an input stream.
     *
     * @param input Input stream to be piped to the process's STDIN
     * @return New Jaxec instance with the specified STDIN content
     */
    public Jaxec withStdin(final InputStream input) {
        if (input == null) {
            throw new IllegalArgumentException("The STDIN can't be NULL");
        }
        return new Jaxec(
            this.builder, this.arguments, this.check,
            input, this.environment, this.timeout
        );
    }

    /**
     * With this new environment variable.
     *
     * @param name The name of the variable
     * @param value The value of it
     * @return New Jaxec instance with the specified STDIN content
     * @since 0.5.0
     */
    public Jaxec withEnv(final String name, final String value) {
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException(
                "The name of the env variable can't be NULL or empty"
            );
        }
        if (value == null) {
            throw new IllegalArgumentException(
                "The value of the env variable can't be NULL"
            );
        }
        final Map<String, String> env = new HashMap<>(this.environment);
        env.put(name, value);
        return new Jaxec(
            this.builder, this.arguments, this.check,
            this.stdin, env, this.timeout
        );
    }

    /**
     * Bounds the execution by wall clock.
     *
     * @param span How long to wait for the process before killing it
     * @return New Jaxec instance with the specified timeout
     * @since 0.6.0
     */
    public Jaxec withTimeout(final Duration span) {
        if (span == null) {
            throw new IllegalArgumentException("The timeout can't be NULL");
        }
        return new Jaxec(
            this.builder, this.arguments, this.check,
            this.stdin, this.environment, span
        );
    }

    /**
     * Executes the command and returns the result.
     * Throws a runtime exception if the command fails.
     *
     * @return Result object containing exit code, stdout, and stderr
     */
    public Result exec() {
        try {
            return this.execUnsafe();
        } catch (final IOException ex) {
            throw new IllegalArgumentException(ex);
        }
    }

    /**
     * Executes the command and returns the result.
     * This method may throw a checked IOException.
     *
     * @return Result object containing exit code, stdout, and stderr
     * @throws IOException If the process cannot be started or I/O error occurs
     */
    public Result execUnsafe() throws IOException {
        Logger.debug(this, "+%s", String.join(" ", this.arguments));
        final Map<String, String> env = new HashMap<>(this.builder.environment());
        env.putAll(this.environment);
        final ProcessBuilder bdr = new ProcessBuilder(new ArrayList<>(this.arguments));
        bdr.directory(this.builder.directory());
        bdr.redirectInput(this.builder.redirectInput());
        bdr.redirectOutput(this.builder.redirectOutput());
        bdr.redirectError(this.builder.redirectError());
        bdr.redirectErrorStream(this.builder.redirectErrorStream());
        bdr.environment().clear();
        bdr.environment().putAll(env);
        final Process proc = bdr.start();
        final FutureTask<Void> feeding = new FutureTask<>(
            () -> {
                try (OutputStream stream = proc.getOutputStream()) {
                    this.sendStdin(stream);
                }
                return null;
            }
        );
        final Thread feeder = new Thread(feeding, "jaxec-stdin");
        feeder.setDaemon(true);
        feeder.start();
        final VerboseProcess.Result result;
        try (VerboseProcess vproc = new VerboseProcess(proc, Level.INFO, Level.WARNING)) {
            result = this.outcome(proc, vproc);
            Jaxec.awaitFeeding(feeding);
            if (this.check && result.code() != 0) {
                Logger.error(this, result.stderr());
                throw new IllegalArgumentException(
                    String.format(
                        "Non-zero exit code #%d of '%s'",
                        result.code(), this.arguments.iterator().next()
                    )
                );
            }
        }
        return new Result() {
            @Override
            public int code() {
                return result.code();
            }

            @Override
            public String stdout() {
                return result.stdout();
            }

            @Override
            public String stderr() {
                return result.stderr();
            }
        };
    }

    private VerboseProcess.Result outcome(final Process proc, final VerboseProcess vproc) {
        final FutureTask<VerboseProcess.Result> task = new FutureTask<>(vproc::waitFor);
        final Thread thread = new Thread(task, "jaxec-waiting");
        thread.setDaemon(true);
        thread.start();
        try {
            return task.get(this.timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (final TimeoutException ex) {
            proc.destroyForcibly();
            throw new IllegalArgumentException(
                Logger.format(
                    "Timeout of %[ms]s expired for '%s'",
                    this.timeout.toMillis(), this.arguments.iterator().next()
                ),
                ex
            );
        } catch (final ExecutionException ex) {
            throw new IllegalStateException(ex);
        } catch (final InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    private void sendStdin(final OutputStream stream) throws IOException {
        final byte[] buffer = new byte[1024];
        while (true) {
            final int len = this.stdin.read(buffer);
            if (len < 0) {
                break;
            }
            stream.write(buffer, 0, len);
        }
    }

    private static void awaitFeeding(final FutureTask<Void> feeding) throws IOException {
        try {
            feeding.get();
        } catch (final InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        } catch (final ExecutionException ex) {
            throw new IOException(ex);
        }
    }
}
