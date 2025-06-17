package net.pincette.csstoxslfo.fop;

import static java.lang.System.getenv;
import static java.util.Arrays.stream;
import static java.util.Optional.ofNullable;
import static java.util.logging.Logger.getGlobal;
import static net.pincette.csstoxslfo.Util.addMerge;
import static net.pincette.csstoxslfo.Util.createPreprocessorFilter;
import static net.pincette.csstoxslfo.Util.createUrl;
import static net.pincette.csstoxslfo.Util.printCommonUsage;
import static net.pincette.csstoxslfo.Util.printUserAgentParameters;
import static net.pincette.util.ImmutableBuilder.create;
import static net.pincette.util.StreamUtil.tail;
import static net.pincette.util.Util.getParent;
import static net.pincette.util.Util.printStackTrace;
import static net.pincette.util.Util.tryToDoRethrow;
import static net.pincette.util.Util.tryToGetRethrow;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import javax.xml.stream.XMLOutputFactory;
import net.pincette.csstoxslfo.CSSToXSLFOFilter;
import net.pincette.csstoxslfo.Configuration;
import net.pincette.function.SideEffect;
import net.pincette.xml.sax.ProtectEventHandlerFilter;
import net.pincette.xml.sax.Tee;
import net.pincette.xml.stream.EventWriterContentHandler;
import org.apache.fop.apps.FOUserAgent;
import org.apache.fop.apps.FopFactory;
import org.apache.fop.apps.FopFactoryBuilder;
import org.apache.fop.configuration.DefaultConfiguration;
import org.apache.fop.configuration.DefaultConfigurationBuilder;
import org.xml.sax.ContentHandler;
import org.xml.sax.InputSource;
import org.xml.sax.XMLFilter;

/**
 * Convenience class for the conversion from CSS to the new FOP XSL-FO formatter.
 *
 * @author Werner Donné
 */
public class CSSToFOP {
  private static final String DEBUG_FO_FILE = "DEBUG_FO_FILE";

  private static FOUserAgent agent(
      final ConfigurationFOP configurationFOP, final FopFactory factory) {
    final FOUserAgent agent =
        configurationFOP.getAgent() != null
            ? configurationFOP.getAgent()
            : factory.newFOUserAgent();

    if (configurationFOP.getEventListener() != null) {
      agent
          .getEventBroadcaster()
          .addEventListener(e -> configurationFOP.getEventListener().accept(e));
    }

    return agent;
  }

  private static URI baseUri(final ConfigurationFOP configurationFOP) {
    return ofNullable(configurationFOP.getConfigUrl())
        .flatMap(u -> tryToGetRethrow(() -> new URI(getParent(u.toString(), "/"))))
        .orElseGet(
            () ->
                ofNullable(configurationFOP.getConfigFile())
                    .map(File::toURI)
                    .orElseGet(() -> new File(".").toURI()));
  }

  private static Optional<DefaultConfiguration> configuration(
      final ConfigurationFOP configurationFOP) {
    return ofNullable(configurationFOP.getConfigUrl())
        .flatMap(u -> tryToGetRethrow(u::openStream))
        .flatMap(s -> tryToGetRethrow(() -> new DefaultConfigurationBuilder().build(s)))
        .or(
            () ->
                ofNullable(configurationFOP.getConfigFile())
                    .flatMap(
                        file ->
                            tryToGetRethrow(
                                () -> new DefaultConfigurationBuilder().buildFromFile(file))));
  }

  /**
   * If <code>configurationFOP</code> specifies an output file it is used instead of <code>out
   * </code>.
   */
  public static void convert(
      final InputStream in,
      final InputStream data,
      final OutputStream out,
      final Configuration configuration,
      final ConfigurationFOP configurationFOP) {
    convert(in, data, out, configuration, configurationFOP, factory(configurationFOP));
  }

  private static Optional<ContentHandler> contentHandler(
      final OutputStream out, final ConfigurationFOP configurationFOP, final FopFactory factory) {
    return tryToGetRethrow(
            () ->
                factory.newFop(
                    configurationFOP.getFormat(),
                    agent(configurationFOP, factory),
                    output(out, configurationFOP)))
        .flatMap(fop -> tryToGetRethrow(fop::getDefaultHandler))
        .map(ContentHandler.class::cast);
  }

  public static void convert(
      final InputStream in,
      final InputStream data,
      final OutputStream out,
      final Configuration configuration,
      final ConfigurationFOP configurationFOP,
      final FopFactory factory) {
    filter(data, configuration)
        .flatMap(
            filter ->
                contentHandler(out, configurationFOP, factory)
                    .map(
                        c ->
                            SideEffect.<XMLFilter>run(
                                    () -> filter.setContentHandler(prepareContentHandler(c)))
                                .andThenGet(() -> filter)))
        .ifPresent(filter -> tryToDoRethrow(() -> filter.parse(source(in, configuration))));
  }

  public static FopFactory factory(final ConfigurationFOP configurationFOP) {
    return create(() -> new FopFactoryBuilder(baseUri(configurationFOP)))
        .updateIf(() -> configuration(configurationFOP), FopFactoryBuilder::setConfiguration)
        .build()
        .build();
  }

  private static Optional<XMLFilter> filter(
      final InputStream data, final Configuration configuration) {
    return tryToGetRethrow(() -> addMerge(data, configuration))
        .map(reader -> new ProtectEventHandlerFilter(true, true, reader))
        .map(parent -> preprocessor(parent, configuration))
        .flatMap(
            parent ->
                tryToGetRethrow(
                    () ->
                        new CSSToXSLFOFilter(
                            configuration,
                            parent,
                            System.getProperty("net.pincette.csstoxslfo.debug") != null)));
  }

  private static String[] fopOptions(final String[] args) {
    return tail(stream(args).dropWhile(CSSToFOP::notFop)).toArray(String[]::new);
  }

  private static boolean isHelp(final String[] args) {
    return stream(args).anyMatch(s -> "-h".equals(s) || "--help".equals(s));
  }

  @SuppressWarnings("squid:S106") // Not logging.
  public static void main(final String[] args) {
    if (isHelp(args)) {
      usage(0);
    }

    final String[] options = nonFopOptions(args);
    final Configuration configuration = new Configuration(options); // Modifies the array.
    final String[] remainingOptions =
        stream(options).filter(Objects::nonNull).toArray(String[]::new);

    if (remainingOptions.length > 1) {
      usage(1);
    }

    try {
      final ConfigurationFOP configurationFOP = new ConfigurationFOP(fopOptions(args));
      final URL url = remainingOptions.length == 1 ? createUrl(remainingOptions[0]) : null;
      final Supplier<String> tryUrl = () -> url != null ? url.toString() : "";

      configuration
          .getParameters()
          .put(
              "base-url",
              configuration.getBaseUrl() != null
                  ? configuration.getBaseUrl().toString()
                  : tryUrl.get());

      if (configuration.getBaseUrl() == null) {
        configuration.setBaseUrl(url);
      }

      convert(
          url != null ? url.openStream() : System.in,
          null,
          System.out,
          configuration,
          configurationFOP);
    } catch (IllegalArgumentException | MalformedURLException e) {
      usage(1);
    } catch (Exception e) {
      getGlobal().severe(e.getMessage());
      printStackTrace(e);
    }
  }

  private static String[] nonFopOptions(final String[] args) {
    return stream(args).takeWhile(CSSToFOP::notFop).toArray(String[]::new);
  }

  private static boolean notFop(final String s) {
    return !"-fop".equals(s);
  }

  private static OutputStream output(
      final OutputStream out, final ConfigurationFOP configurationFOP) {
    return ofNullable(configurationFOP.getOutputFile())
        .flatMap(file -> tryToGetRethrow(() -> new FileOutputStream(file)))
        .map(OutputStream.class::cast)
        .orElse(out);
  }

  private static ContentHandler prepareContentHandler(final ContentHandler handler) {
    return ofNullable(getenv(DEBUG_FO_FILE))
        .map(CSSToFOP::writer)
        .map(w -> (ContentHandler) new Tee(new ContentHandler[] {handler, w}))
        .orElse(handler);
  }

  private static XMLFilter preprocessor(final XMLFilter parent, final Configuration configuration) {
    return ofNullable(configuration.getPreprocessors())
        .flatMap(p -> tryToGetRethrow(() -> createPreprocessorFilter(p, parent)))
        .orElse(parent);
  }

  private static InputSource source(final InputStream in, final Configuration configuration) {
    final InputSource source = new InputSource(in);

    if (configuration.getBaseUrl() != null) {
      source.setSystemId(configuration.getBaseUrl().toString());
    }

    return source;
  }

  @SuppressWarnings("squid:S106") // Not logging.
  private static void usage(final int code) {
    System.err.println("Usage: net.pincette.csstoxslfo.fop.CSSToFOP");
    printCommonUsage(System.err);
    System.err.println("  -fop options: the rest of the command-line is for FOP");
    System.err.println();
    printUserAgentParameters(System.err);
    System.exit(code);
  }

  private static ContentHandler writer(final String file) {
    return tryToGetRethrow(
            () ->
                new EventWriterContentHandler(
                    XMLOutputFactory.newDefaultFactory()
                        .createXMLEventWriter(new FileOutputStream(file))))
        .orElse(null);
  }
}
