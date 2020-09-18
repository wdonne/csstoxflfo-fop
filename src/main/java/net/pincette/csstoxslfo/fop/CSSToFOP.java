package net.pincette.csstoxslfo.fop;

import static java.util.logging.Logger.getGlobal;
import static net.pincette.csstoxslfo.Util.addMerge;
import static net.pincette.csstoxslfo.Util.createPreprocessorFilter;
import static net.pincette.csstoxslfo.Util.createUrl;
import static net.pincette.csstoxslfo.Util.printCommonUsage;
import static net.pincette.csstoxslfo.Util.printUserAgentParameters;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import net.pincette.csstoxslfo.CSSToXSLFOFilter;
import net.pincette.csstoxslfo.Configuration;
import net.pincette.util.Util.GeneralException;
import net.pincette.xml.sax.ProtectEventHandlerFilter;
import org.apache.fop.apps.FOUserAgent;
import org.apache.fop.apps.FopFactory;
import org.apache.fop.apps.FopFactoryBuilder;
import org.apache.fop.configuration.DefaultConfigurationBuilder;
import org.apache.xmlgraphics.io.Resource;
import org.apache.xmlgraphics.io.ResourceResolver;
import org.xml.sax.InputSource;
import org.xml.sax.XMLFilter;

/**
 * Convenience class for the conversion from CSS to the new FOP XSL-FO formatter.
 *
 * @author Werner Donn\u00e9
 */
public class CSSToFOP {
  /** @see ConfigurationFOP#setFormat */
  public static void convert(
      final URL in, final OutputStream out, final URL userAgentStyleSheet, final String format)
      throws IOException {
    convert(
        in.openStream(),
        null,
        out,
        null,
        userAgentStyleSheet,
        null,
        new HashMap<>(),
        null,
        format,
        null,
        false,
        null);
  }

  /** @see ConfigurationFOP#setFormat */
  public static void convert(
      final InputStream in, final InputStream data, final OutputStream out, final String format) {
    convert(in, data, out, null, format);
  }

  /** @see ConfigurationFOP#setFormat */
  public static void convert(
      final InputStream in,
      final InputStream data,
      final OutputStream out,
      final URL userAgentStyleSheet,
      final String format) {
    convert(
        in,
        data,
        out,
        null,
        userAgentStyleSheet,
        null,
        new HashMap<>(),
        null,
        format,
        null,
        false,
        null);
  }

  /** @see ConfigurationFOP#setFormat */
  public static void convert(
      final InputStream in,
      final InputStream data,
      final OutputStream out,
      final URL baseUrl,
      final URL userAgentStyleSheet,
      final URL catalog,
      final Map<String, String> userAgentParameters,
      final URL[] preprocessors,
      final String format,
      final File configFile,
      final boolean validate) {
    convert(
        in,
        data,
        out,
        baseUrl,
        userAgentStyleSheet,
        catalog,
        userAgentParameters,
        preprocessors,
        format,
        configFile,
        validate,
        null);
  }

  /** @see ConfigurationFOP#setFormat */
  public static void convert(
      final InputStream in,
      final InputStream data,
      final OutputStream out,
      final URL baseUrl,
      final URL userAgentStyleSheet,
      final URL catalog,
      final Map<String, String> userAgentParameters,
      final URL[] preprocessors,
      final String format,
      final File configFile,
      final boolean validate,
      final FOUserAgent agent) {
    final Configuration configuration = new Configuration();
    final ConfigurationFOP configurationFOP = new ConfigurationFOP();

    configuration.setBaseUrl(baseUrl);
    configuration.setUserAgentStyleSheet(userAgentStyleSheet);
    configuration.setCatalog(catalog);
    configuration.setParameters(userAgentParameters);
    configuration.setPreprocessors(preprocessors);
    configuration.setValidationMode(validate);

    configurationFOP.setFormat(format);
    configurationFOP.setConfigFile(configFile);
    configurationFOP.setAgent(agent);

    convert(in, data, out, configuration, configurationFOP);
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
    try {
      XMLFilter parent = new ProtectEventHandlerFilter(true, true, addMerge(data, configuration));

      if (configuration.getPreprocessors() != null) {
        parent = createPreprocessorFilter(configuration.getPreprocessors(), parent);
      }

      final XMLFilter filter =
          new CSSToXSLFOFilter(
              configuration, parent, System.getProperty("net.pincette.csstoxslfo.debug") != null);

      final InputSource source = new InputSource(in);

      if (configuration.getHtml()) {
        source.setEncoding("UTF-8");
      }

      if (configuration.getBaseUrl() != null) {
        source.setSystemId(configuration.getBaseUrl().toString());
      }

      final FopFactoryBuilder builder =
          new FopFactoryBuilder(new File(".").toURI(), new CustomResolver());

      if (configurationFOP.getConfigFile() != null) {
        builder.setConfiguration(
            new DefaultConfigurationBuilder().buildFromFile(configurationFOP.getConfigFile()));
      } else {
        if (configurationFOP.getConfigUrl() != null) {
          builder.setConfiguration(
              new DefaultConfigurationBuilder()
                  .build(configurationFOP.getConfigUrl().openStream()));
        }
      }

      final FopFactory factory = builder.build();
      final FOUserAgent agent =
          configurationFOP.getAgent() != null
              ? configurationFOP.getAgent()
              : factory.newFOUserAgent();

      if (configurationFOP.getEventListener() != null) {
        agent
            .getEventBroadcaster()
            .addEventListener(e -> configurationFOP.getEventListener().accept(e));
      }

      filter.setContentHandler(
          factory
              .newFop(
                  configurationFOP.getFormat(),
                  agent,
                  configurationFOP.getOutputFile() != null
                      ? new FileOutputStream(configurationFOP.getOutputFile())
                      : out)
              .getDefaultHandler());

      filter.parse(source);
    } catch (Exception e) {
      throw new GeneralException(e);
    }
  }

  @SuppressWarnings("squid:S106") // Not logging.
  public static void main(final String[] args) {
    try {
      final ConfigurationFOP configurationFOP = new ConfigurationFOP(args);
      final Configuration configuration = new Configuration(args);
      URL url = null;

      for (int i = 0; i < args.length; ++i) {
        if (args[i] != null) {
          if (args[i].equals("-h")) {
            usage(0);
          }

          if (url != null) {
            usage(1);
          }

          url = createUrl(args[i]);
        }
      }

      configuration
          .getParameters()
          .put(
              "base-url",
              configuration.getBaseUrl() != null
                  ? configuration.getBaseUrl().toString()
                  : (url != null ? url.toString() : ""));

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
      net.pincette.util.Util.printStackTrace(e);
    }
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

  private static final class CustomResolver implements ResourceResolver {
    @Override
    public OutputStream getOutputStream(URI uri) throws IOException {
      return new FileOutputStream(new File(uri));
    }

    @Override
    public Resource getResource(URI uri) throws IOException {
      return new Resource(
          "resource".equals(uri.getScheme())
              ? CSSToFOP.class.getResourceAsStream(uri.getPath())
              : uri.toURL().openStream());
    }
  }
}
