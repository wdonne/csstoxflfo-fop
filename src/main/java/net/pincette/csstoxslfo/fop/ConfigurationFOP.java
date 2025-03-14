package net.pincette.csstoxslfo.fop;

import static java.util.Arrays.stream;
import static java.util.stream.Stream.concat;
import static net.pincette.util.Util.tryToDoRethrow;

import java.io.File;
import java.net.URL;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.apache.fop.apps.FOPException;
import org.apache.fop.apps.FOUserAgent;
import org.apache.fop.cli.CommandLineOptions;
import org.apache.fop.events.Event;

/**
 * FOP specific configuration parameters.
 *
 * @author Werner Donné
 */
public class ConfigurationFOP {
  private FOUserAgent agent;
  private File configFile;
  private URL configUrl;
  private Consumer<Event> eventListener;
  private String format;
  private File outputFile;

  public ConfigurationFOP() {}

  /** Initializes from FOP command-line parameters. */
  public ConfigurationFOP(final String[] args) {
    final FopCommandLine options = new FopCommandLine();

    tryToDoRethrow(
        () -> options.parse(concat(stream(args), Stream.of("-fo", "-")).toArray(String[]::new)));

    setAgent(options.getFOUserAgent());
    setConfigFile(options.getUserConfigFile());
    setOutputFile(options.getOutputFile());
  }

  /**
   * @see ConfigurationFOP#setAgent
   */
  public FOUserAgent getAgent() {
    return agent;
  }

  /** The user agent. Can be <code>null</code>. */
  public void setAgent(final FOUserAgent agent) {
    this.agent = agent;
  }

  /**
   * @see ConfigurationFOP#setConfigFile
   */
  public File getConfigFile() {
    return configFile;
  }

  /** The user config file. Can be <code>null</code>. */
  public void setConfigFile(final File configFile) {
    this.configFile = configFile;
  }

  /**
   * @see ConfigurationFOP#setConfigUrl
   */
  public URL getConfigUrl() {
    return configUrl;
  }

  /** The user config URL. Can be <code>null</code>. */
  public void setConfigUrl(final URL configUrl) {
    this.configUrl = configUrl;
  }

  public Consumer<Event> getEventListener() {
    return eventListener;
  }

  public void setEventListener(final Consumer<Event> eventListener) {
    this.eventListener = eventListener;
  }

  /**
   * @see ConfigurationFOP#setFormat
   */
  public String getFormat() {
    return format != null ? format : "application/pdf";
  }

  /** The output format (MIME type). The default is application/pdf. */
  public void setFormat(final String format) {
    this.format = format;
  }

  /**
   * @see ConfigurationFOP#setOutputFile
   */
  public File getOutputFile() {
    return outputFile;
  }

  /** The output file. May be <code>null</code>. */
  public void setOutputFile(final File outputFile) {
    this.outputFile = outputFile;
  }

  private static class FopCommandLine extends CommandLineOptions {
    @Override
    public FOUserAgent getFOUserAgent() {
      return super.getFOUserAgent();
    }

    @Override
    public String getOutputFormat() throws FOPException {
      return super.getOutputFormat();
    }
  }
}
