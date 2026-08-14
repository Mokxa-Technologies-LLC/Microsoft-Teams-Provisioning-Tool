package org.joget.mokxa.plugin;

import org.joget.apps.app.service.AppUtil;
import org.joget.mokxa.handler.CreateChannelHandler;
import org.joget.mokxa.handler.CreateTabHandler;
import org.joget.mokxa.handler.CreateTeamHandler;
import org.joget.mokxa.service.GraphAuthUtil;
import org.joget.mokxa.mapper.StorageMapper;
import org.joget.mokxa.util.DebugLogger;
import org.joget.plugin.base.DefaultApplicationPlugin;
import java.util.Map;

public class MicrosoftTeamsProvisioningTool extends DefaultApplicationPlugin {

    @Override
    public String getName() {
        return "Microsoft Teams Provisioning Tool";
    }

    @Override
    public String getVersion() {
        return "1.0.0";
    }

    @Override
    public String getDescription() {
        return "Creates Teams team or channel via Graph API and stores IDs in form fields.";
    }

    @Override
    public String getLabel() {
        return "Microsoft Teams - Create Team or Channel";
    }

    @Override
    public Object execute(Map properties) {
        DebugLogger.init(properties);
        DebugLogger.info(getClassName(), "Plugin execution started");

        String operation = (String) properties.get("operation");
        DebugLogger.info(getClassName(), "Operation requested: " + operation);
        if (operation == null) {
            DebugLogger.error(getClassName(), new RuntimeException(), "Operation not specified");
            DebugLogger.clear();
            return null;
        }

        try {
            DebugLogger.info(getClassName(), "Getting Graph access token");
            String token = GraphAuthUtil.getAccessToken(properties);
            if ("createTeam".equals(operation)) {
                DebugLogger.info(getClassName(), "Executing createTeam flow");
                Map<String, String> result = CreateTeamHandler.execute(properties, token);
                DebugLogger.info(getClassName(), "createTeam result: " + result);
                StorageMapper.store(result, properties);
            } else if ("createChannel".equals(operation)) {
                DebugLogger.info(getClassName(), "Executing createChannel flow");
                Map<String, String> result = CreateChannelHandler.execute(properties, token);
                DebugLogger.info(getClassName(), "createChannel result: " + result);
                StorageMapper.store(result, properties);
            } else if ("createTab".equals(operation)) {
                DebugLogger.info(getClassName(), "Executing createTab flow");
                Map<String, String> result = CreateTabHandler.execute(properties, token);
                DebugLogger.info(getClassName(), "createTab result: " + result);
                StorageMapper.store(result, properties);
            } else {
                DebugLogger.warn(getClassName(), "Unsupported operation: " + operation);
            }
        } catch (Exception e) {
            DebugLogger.error(getClassName(), e, "Execution failed");
        } finally {
            DebugLogger.info(getClassName(), "Plugin execution completed");
            DebugLogger.clear();
        }
        return null;
    }

    @Override
    public String getPropertyOptions() {
        return AppUtil.readPluginResource(getClassName(), "/properties/MicrosoftTeamsProvisioningTool.json", null, true, null);
    }
}