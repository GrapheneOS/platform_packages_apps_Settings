# Settings Platform API Contract Schema Specification

This document defines the formal schema specification and semantic rules for the Settings Platform API contract file:
👉 **`settings_api.json`**

This schema is designed to capture the static access footprint of the Settings Platform. When we open-source the contract, this document provides OEMs and partner teams with a reliable layout specification to audit Settings Platform stubs or integrate with automated clients.

---

## 1. Schema Structure Overview

The contract is formatted as a single JSON object containing two main arrays:
1.  **`screens`**: Lists all declarative UI screens.
2.  **`preferences`**: Lists all individual settings preferences (toggle switches, sliders, string inputs, etc.) mapped under their respective screens.

### Visual Tree Layout:
```text
ApiContractFile (Root Object)
 ├── screens: Array of ApiScreenContract
 └── preferences: Array of ApiPreferenceContract
```

---

## 2. Detailed Field Specifications

### A. `ApiScreenContract` (Screen Model)
Describes a system settings page or sub-page.

| Field Name | JSON Type | Description | Required / Optional |
| :--- | :--- | :--- | :--- |
| `screenKey` | `String` | Globally unique identifier for the screen (e.g., `api_adaptive_connectivity`). | **Required** |
| `purpose` | `String` | Resolved human-readable string explaining what settings are hosted on this screen. | **Required** |
| `parameters` | `Array<ApiParamContract>` | Rich stubs describing the dynamic parameters required to construct/open the screen. | **Required** (can be empty `[]`) |
| `sensitivity` | `String` | Security and exposure gating level. | **Required** |
| `permissions` | `Array<String>` | High-level Android system permissions required to read/interact with this screen. | **Required** (can be empty `[]`) |
| `preconditions` | `Array<String>` | Resolved human-readable strings describing hardware/carrier preconditions required to access the screen. | **Required** (can be empty `[]`) |

---

### B. `ApiPreferenceContract` (Preference Model)
Describes a specific settings preference toggle or slider mapped under a screen.

| Field Name | JSON Type | Description | Required / Optional |
| :--- | :--- | :--- | :--- |
| `screenKey` | `String` | The unique key of the parent screen hosting this preference. | **Required** |
| `prefKey` | `String` | Globally unique identifier for the preference (e.g., `wifi_notify_open_networks`). | **Required** |
| `type` | `String` | Static or dynamic type validator class name representing the preference value bounds (e.g., `AnyBoolean`, `IntInRange:0:100:1`). | **Required** |
| `purpose` | `String` | Resolved human-readable explanation of what this preference controls. | **Required** |
| `parameters` | `Array<ApiParamContract>` | Rich stubs describing dynamic parameters needed to read/write this specific preference. | **Required** (can be empty `[]`) |
| `sensitivity` | `String` | Security and exposure gating level. | **Required** |
| `get` | `ApiAccessContract?` | Rules and constraints guarding the **read (getter)** action. | **Optional** (`null` implies unreadable) |
| `set` | `ApiAccessContract?` | Rules and constraints guarding the **write (setter)** action. | **Optional** (`null` implies read-only) |

---

### C. `ApiParamContract` (Parameter Stub)
Describes a dynamic parameter requirement.

| Field Name | JSON Type | Description | Required / Optional |
| :--- | :--- | :--- | :--- |
| `name` | `String` | Key name of the parameter (e.g., `package`, `ACCOUNT_NAME`). | **Required** |
| `type` | `String` | API type validator representing the required value domain (e.g., `Accounts`, `SavedNetwork`). | **Required** |
| `purpose` | `String` | Resolved human-readable string explaining the purpose of this parameter. | **Required** |
| `required` | `Boolean` | Boolean flag indicating if the parameter is mandatory to compile/execute. | **Required** |

---

### D. `ApiAccessContract` (Access Guard Rules)
Describes the access conditions (permissions and preconditions) required to execute a read or write.

| Field Name | JSON Type | Description | Required / Optional |
| :--- | :--- | :--- | :--- |
| `permissions` | `Array<String>` | Android platform permissions required to perform this action (e.g., `android.permission.WRITE_SECURE_SETTINGS`). | **Required** (can be empty `[]`) |
| `preconditions` | `Array<String>` | Resolved human-readable strings describing runtime preconditions required to perform the action. | **Required** (can be empty `[]`) |

---

## 3. Key Enums & Gating Semantics

### A. Sensitivity Levels (`sensitivity`)
Every screen and preference must declare its sensitivity level. This controls the visibility and permission bounds of the API for downstream automated agents:

*   **`NoSensitivity`**: Standard settings available to all verified agents.
*   **`DoNotExpose`**: Private settings that are completely hidden from external clients.
*   **`RequiresConfirmation`**: Settings that can only be modified after explicit user confirmation.
*   **`DeepLinkOnly`**: Settings that cannot be modified programmatically; the client must navigate/deep-link the user to the physical UI screen.
*   **`MustProvideUndo`**: Settings that can be modified programmatically but must present the user with a post-action undo/revert option.
*   **`Unknown`**: Fallback level for obsolete, unmapped, or error-state sensitivities.

---

## 4. Formal JSON Schema (Draft 2020-12)

To allow automated tools, IDEs, or CI pipelines to natively validate `settings_api.json`, the contract must conform to the following JSON Schema:

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "title": "SettingsApiContractFile",
  "type": "object",
  "required": ["screens", "preferences"],
  "properties": {
    "screens": {
      "type": "array",
      "items": { "$ref": "#/$defs/ApiScreenContract" }
    },
    "preferences": {
      "type": "array",
      "items": { "$ref": "#/$defs/ApiPreferenceContract" }
    }
  },
  "$defs": {
    "ApiParamContract": {
      "type": "object",
      "required": ["name", "type", "purpose", "required"],
      "properties": {
        "name": { "type": "string" },
        "type": { "type": "string" },
        "purpose": { "type": "string" },
        "required": { "type": "boolean" }
      }
    },
    "ApiAccessContract": {
      "type": "object",
      "required": ["permissions", "preconditions"],
      "properties": {
        "permissions": {
          "type": "array",
          "items": { "type": "string" }
        },
        "preconditions": {
          "type": "array",
          "items": { "type": "string" }
        }
      }
    },
    "ApiScreenContract": {
      "type": "object",
      "required": ["screenKey", "purpose", "parameters", "sensitivity", "permissions", "preconditions"],
      "properties": {
        "screenKey": { "type": "string" },
        "purpose": { "type": "string" },
        "parameters": {
          "type": "array",
          "items": { "$ref": "#/$defs/ApiParamContract" }
        },
        "sensitivity": {
          "type": "string",
          "enum": ["NoSensitivity", "DoNotExpose", "RequiresConfirmation", "DeepLinkOnly", "MustProvideUndo", "Unknown"]
        },
        "permissions": {
          "type": "array",
          "items": { "type": "string" }
        },
        "preconditions": {
          "type": "array",
          "items": { "type": "string" }
        }
      }
    },
    "ApiPreferenceContract": {
      "type": "object",
      "required": ["screenKey", "prefKey", "type", "purpose", "parameters", "sensitivity", "get", "set"],
      "properties": {
        "screenKey": { "type": "string" },
        "prefKey": { "type": "string" },
        "type": { "type": "string" },
        "purpose": { "type": "string" },
        "parameters": {
          "type": "array",
          "items": { "$ref": "#/$defs/ApiParamContract" }
        },
        "sensitivity": {
          "type": "string",
          "enum": ["NoSensitivity", "DoNotExpose", "RequiresConfirmation", "DeepLinkOnly", "MustProvideUndo", "Unknown"]
        },
        "get": {
          "oneOf": [
            { "type": "null" },
            { "$ref": "#/$defs/ApiAccessContract" }
          ]
        },
        "set": {
          "oneOf": [
            { "type": "null" },
            { "$ref": "#/$defs/ApiAccessContract" }
          ]
        }
      }
    }
  }
}
```
