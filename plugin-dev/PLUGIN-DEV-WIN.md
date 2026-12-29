# Setting up the plugin development environment on Windows

## Prepare the core development environment

Follow [this instruction](../dev-win/DEV-WIN.md) to set up the core development environment.

Check items in this checklist:

- Headwind MDM works on `http://localhost:8080`
- IntelliJ IDEA can build and run the Headwind MDM core module

## Initialize the new plugin

In the command line prompt, run these commands:

```
cd C:\Projects\hmdm-server-v7\plugin-dev
create-plugin-simple.bat
```

Answer the script questions (keep the packaging type as **war** as suggested), then build Headwind MDM as suggested by the script.

```
cd ..
mvn install
```

## Deploy the new plugin

To deploy the new plugin, you need to:
- Copy the XML context (configuration) file to `%CATALINA_HOME%\conf\Catalina\localhost\plugins#pluginid.xml`
- Copy the WAR file to `%CATALINA_HOME%\webapps`.

This could be done by unzipping the file `plugins\pluginid\target\pluginid-X.X.X.zip` (X.X.X is the plugin version, defaults to 0.1.0) in the `%CATALINA_HOME%` directory.

Alternatively, use the deployment command (replace `pluginid` with the plugin identifier):

```
cd C:\Projects\hmdm-server-v7
dev-win\deploy-plugin.bat pluginid

copy plugins\pluginid\target\context.xml %CATALINA_HOME%\conf\Catalina\localhost\plugins#pluginid.xml
copy plugins\pluginid\target\pluginid-0.1.0.war %CATALINA_HOME%\webapps\plugins#pluginid.war
```

The deployment takes a few seconds. After the plugin is deployed, reload the page at `http://localhost:8080` - you should see the new entry in **Settings** and **Functions** menus.

## Redeploy after making changes

The AI-assisted development flow may exclude the IDE. After making changes, rebuild the plugin, running commands:

```
cd C:\Projects\hmdm-server-v7\plugins\pluginid
mvn install
```

After the successful build, deploy changes by running the script

    deploy-pluginid.bat

This script copies the WAR file 

## Deploy via IDEA and debug the back-end

In this workflow, IntelliJ IDEA builds and deploys **only the plugin**. The core application (`ROOT.war`) is already running on Tomcat and is not rebuilt or redeployed.

The plugin runs in the same Java process as the core, so the debugger is attached to the same port **5005**.

In the steps below, replace `pluginid` with your plugin identifier.

### Check the prerequisites

- Headwind MDM works on `http://localhost:8080`.
- Tomcat is started with the debug port 5005 (see **Turn on debugging** in the [core developer manual](../dev-win/DEV-WIN.md)). The following command must show a `LISTENING` line:

```
netstat -ano | findstr :5005
```

- The whole project has been built at least once by running `mvn install` in `C:\Projects\hmdm-server-v7`. This puts the modules required by the plugin in the local Maven repository.
- The plugin packaging is **war**: `plugins\pluginid\pom.xml` contains `<packaging>war</packaging>`, and `server\pom.xml` has no active dependency on the plugin.

### Open the project in IntelliJ IDEA

Run IntelliJ IDEA from the Windows start menu, and open the `C:\Projects\hmdm-server-v7` directory (the whole project, not the plugin directory).

If the plugin was created while the project was open, click **Reload All Maven Projects** in the **Maven** tool window. The plugin must appear in the list of modules.

### Integrate the plugin deployment script

In IntelliJ IDEA main menu, open **File → Settings → Tools → External Tools → +**.

Name: **Deploy pluginid**

Program: **cmd.exe**

Arguments: **/c dev-win\deploy-plugin.bat pluginid**

Working directory: **\$ProjectFileDir\$**

*The script keeps the existing Tomcat context file. If you change `plugins\pluginid\conf\context.xml`, rebuild the plugin and run the script once with the `/f` option to overwrite it.*

*If the script reports that `CATALINA_HOME` is not set, restart IntelliJ IDEA: it doesn't see environment variables added after it was started.*

### Create the remote debug configuration

In IntelliJ IDEA main menu, open **Run → Edit Configurations → + → Remote JVM Debug**.

Name: **Plugin pluginid**

Leave all fields as default (Debugger mode: **Attach to remote JVM**, Transport: **Socket**, Host: **localhost**, Port: **5005**).

Use module classpath: **pluginid**

Before Launch (keep this order):

- Run Maven Goal

Working directory: `C:\Projects\hmdm-server-v7\plugins\pluginid`

Command line:

```
install -DskipTests
```

- Run External Tool

```
Deploy pluginid
```

*Make sure the Maven working directory is the plugin directory. If it is the project root, the whole project is rebuilt on each launch.*

### Launch the debug session

If the core debug session (**Tomcat**) is active, stop it first: Tomcat accepts only one debugger at a time.

Select the **Plugin pluginid** configuration and click `Debug`. IDEA builds the plugin, copies the WAR file to Tomcat, and attaches the debugger. Tomcat then redeploys the plugin, which may take several seconds more.

To check that debugging works:

- Set a breakpoint in the `license()` method of `plugins\pluginid\src\main\java\com\hmdm\plugins\pluginid\rest\<Pluginid>Resource.java`.
- Open **http://localhost:8080** in the browser and log in.
- Open this URL in the same browser: `http://localhost:8080/plugins/pluginid/rest/private/plugin-pluginid/license`

IDEA should stop at the breakpoint.

You can debug the core in the same session, too: breakpoints in the core classes work as long as the deployed `ROOT.war` was built from the same source code.

### HotSwap - update code without redeploying (optional)

Open **Settings → Build, Execution, Deployment → Debugger → HotSwap**, and set **Reload classes after compilation → Always**.

After changing the code during the debug session, click **Ctrl-F9** to compile updated classes and upload them to the active JVM.

HotSwap can only update the code inside existing methods. In other cases (new methods, fields or annotations, changed resources, Liquibase changelog or front-end), stop the debug session and click `Debug` again to redeploy the plugin.

### Changing the shared modules

The core and the plugin WAR files contain their own copies of the shared modules, such as `common`. If you change a shared module, run `mvn install` in `C:\Projects\hmdm-server-v7`, then deploy both the core and the plugin:

```
dev-win\deploy-war.bat
dev-win\deploy-plugin.bat pluginid
```

### Troubleshooting

- **Unable to open debugger port (localhost:5005)**: Tomcat is not running, debugging is not turned on in the Tomcat service settings, or another debugger is already attached.
- **The breakpoint is not hit, or is shown as not verified**: wait until Tomcat finishes the deployment. If this doesn't help, check for errors in `%CATALINA_HOME%\logs`, and make sure the plugin has been rebuilt after the last code change.
- **"... .war is not found. Build the plugin first"**: check that the plugin packaging is **war** and that the Maven goal precedes the external tool in the **Before Launch** list.
- **The plugin doesn't start, or its REST API returns error 403 while you are logged in**: check that `%CATALINA_HOME%\conf\Catalina\localhost\ROOT.xml` contains `<Context crossContext="true">` and `<Parameter name="session.class" value="Db"/>`. See **Troubleshooting** in the [plugin development tools](README.md) document.

## Debug the front-end

In debug mode, the back-end is running on port 8080 (Tomcat), whereas the front-end core and plugins are running via **pnpm** on separate ports. See more details in the [front-end dev guide](..\FRONTEND_DEV_GUIDE.md).

The recommended browser for debugging the front-end is **Chrome**.

To run the plugin front-end in debug mode, first run the core in debug mode. See the section **Running Headwind MDM core in debug mode** in the [core developer manual](..\dev-win\DEV-WIN.md).

Once done, run the plugin front-end via **pnpm** in the same way:

```
cd plugins\pluginid\src\main\web
pnpm run start
```

This will start application in development mode (the port specified at the plugin creation time is used, you don't need to specify it in the URL explicitily).

Open the Chrome with disabled CORS (see how to in the [core developer manual](..\dev-win\DEV-WIN.md)), and open `http://localhost:4200`. 

The web console will contain the core module and a single plugin (the one being debugged). Use the Chrome developer console to trace TypeScript errors.
