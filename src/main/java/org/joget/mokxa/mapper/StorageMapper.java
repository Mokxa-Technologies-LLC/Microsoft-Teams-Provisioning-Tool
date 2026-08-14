package org.joget.mokxa.mapper;

import org.joget.apps.app.dao.FormDefinitionDao;
import org.joget.apps.app.model.AppDefinition;
import org.joget.apps.app.service.AppUtil;
import org.joget.apps.form.dao.FormDataDao;
import org.joget.apps.form.model.FormRow;
import org.joget.apps.form.model.FormRowSet;
import org.joget.commons.util.LogUtil;
import org.joget.mokxa.util.DebugLogger;
import org.joget.workflow.util.WorkflowUtil;

import java.util.Date;
import java.util.Map;

public class StorageMapper {

    public static void store(Map<String, String> result, Map properties) {
        DebugLogger.info(StorageMapper.class.getName(), "Storage mapping started");
        String formDefId = (String) properties.get("formDefId");
        if (formDefId == null || formDefId.isEmpty()) {
            DebugLogger.warn(StorageMapper.class.getName(), "No target form ID provided");
            return;
        }
        DebugLogger.info(StorageMapper.class.getName(), "Target formDefId: " + formDefId);


        Object request = WorkflowUtil.getHttpServletRequest();
        String primaryKeyValue = resolveRecordId(properties, request);
        if (primaryKeyValue == null || primaryKeyValue.isEmpty()) {
            DebugLogger.warn(StorageMapper.class.getName(), "No record id resolved. Skipping storage for form: " + formDefId);
            return;
        }
        DebugLogger.info(StorageMapper.class.getName(), "Target record id: " + primaryKeyValue);

        try {
            // Get table name from form definition
            AppDefinition appDef = AppUtil.getCurrentAppDefinition();
            FormDefinitionDao formDefinitionDao = (FormDefinitionDao) AppUtil.getApplicationContext().getBean("formDefinitionDao");
            String tableName = formDefinitionDao.loadById(formDefId, appDef).getTableName();
            DebugLogger.info(StorageMapper.class.getName(), "Resolved table name: " + tableName);

            // Load existing row
            FormDataDao formDataDao = (FormDataDao) AppUtil.getApplicationContext().getBean("formDataDao");
            FormRow row = formDataDao.load(formDefId, tableName, primaryKeyValue);
            if (row == null) {
                row = new FormRow();
                row.setId(primaryKeyValue);
                row.setDateCreated(new Date());
                DebugLogger.info(StorageMapper.class.getName(), "No existing row found. Creating new row for id: " + primaryKeyValue);
            } else {
                DebugLogger.info(StorageMapper.class.getName(), "Existing row found for id: " + primaryKeyValue);
            }

            LogUtil.info(StorageMapper.class.getName(),row.toString());

            boolean updated = false;

            // Team ID mapping
            String teamIdField = (String) properties.get("teamIdField");
            if (teamIdField != null && !teamIdField.isEmpty() && result.containsKey("team.id")) {
                row.setProperty(teamIdField, result.get("team.id"));
                DebugLogger.info(StorageMapper.class.getName(), "Mapped team.id to field " + teamIdField + " with value " + result.get("team.id"));
                updated = true;
            }

            // Channel ID mapping
            String channelIdField = (String) properties.get("channelIdField");
            if (channelIdField != null && !channelIdField.isEmpty() && result.containsKey("channel.id")) {
                row.setProperty(channelIdField, result.get("channel.id"));
                DebugLogger.info(StorageMapper.class.getName(), "Mapped channel.id to field " + channelIdField + " with value " + result.get("channel.id"));
                updated = true;
            }


            // Tab ID mapping
            String tabIdField = (String) properties.get("tabIdField");
            if (tabIdField != null && !tabIdField.isEmpty() && result.containsKey("tab.id")) {
                row.setProperty(tabIdField, result.get("tab.id"));
                DebugLogger.info(StorageMapper.class.getName(), "Mapped tab.id to field " + tabIdField + " with value " + result.get("tab.id"));
                updated = true;
            }


            if (updated) {
                FormRowSet rowSet = new FormRowSet();
                rowSet.add(row);
                formDataDao.saveOrUpdate(formDefId, tableName, rowSet);
                DebugLogger.info(StorageMapper.class.getName(), "Stored values into form record: " + primaryKeyValue);
            } else {
                DebugLogger.warn(StorageMapper.class.getName(), "No field mappings applied. Nothing was stored for record id: " + primaryKeyValue);
            }

        } catch (Exception e) {
            DebugLogger.error(StorageMapper.class.getName(), e, "Failed to update form record");
        }
    }

    private static String resolveRecordId(Map properties, Object request) {

        String configuredRecordId = trimToNull((String) properties.get("recordId"));

        // 1. If provided → return directly (no hash processing)
        if (configuredRecordId != null) {
            DebugLogger.info(StorageMapper.class.getName(),
                    "Using recordId from configuration: " + configuredRecordId);
            return configuredRecordId;
        }

        // 2. Fallback → process.recordId
        String processRecordId = trimToNull(
                AppUtil.processHashVariable("#process.recordId#", AppUtil.getCurrentAssignment(), null, null)
        );

        if (processRecordId != null) {
            DebugLogger.info(StorageMapper.class.getName(),
                    "Using recordId from process context: " + processRecordId);
            return processRecordId;
        }

        DebugLogger.warn(StorageMapper.class.getName(),
                "No recordId found from configuration or process context");

        return null;
    }




    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}