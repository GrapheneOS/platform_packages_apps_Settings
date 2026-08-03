#!/bin/bash
# Copyright (C) 2026 The Android Open Source Project
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

# Resolve the directory of this script
SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)

echo "Running SettingsApiGeneratorTest to extract API contract..."

# Run atest and capture output to a temp file
TEMP_LOG=$(mktemp)

atest SettingsRoboTests:com.android.settings.validation.SettingsApiGeneratorTest > "$TEMP_LOG" 2>&1
ATEST_EXIT_CODE=$?

JSON_OUT="$SCRIPT_DIR/src/com/android/settings/validation/settings_api.json"

# Find the atest results log directory
LOG_DIR=$(grep "Atest results and logs directory: " "$TEMP_LOG" | sed 's/.*Atest results and logs directory: //')

# Locate the isolated java log file inside the Tradefed directory
ISOLATED_LOG=$(ls $LOG_DIR/log/invocation_*/inv_*/SettingsRoboTests/isolated-java-logs_*.txt 2>/dev/null | head -n 1)

if [ -n "$ISOLATED_LOG" ] && [ -f "$ISOLATED_LOG" ]; then
    # Extract JSON payload using sed from the isolated log file
    sed -n '/START_JSON_PAYLOAD/,/END_JSON_PAYLOAD/{/START_JSON_PAYLOAD/d;/END_JSON_PAYLOAD/d;p;}' "$ISOLATED_LOG" > "$JSON_OUT"
else
    echo "Warning: Isolated java log file not found, falling back to console log..."
    # Fallback to console log if isolated log is not found (e.g. if isolation is disabled)
    sed -n '/START_JSON_PAYLOAD/,/END_JSON_PAYLOAD/{/START_JSON_PAYLOAD/d;/END_JSON_PAYLOAD/d;p;}' "$TEMP_LOG" > "$JSON_OUT"
fi

if [ ! -s "$JSON_OUT" ]; then
    echo "Error: Failed to extract JSON payload from test output."
    echo "Test exit code was: $ATEST_EXIT_CODE"
    echo "Log directory was: $LOG_DIR"
    echo "Isolated log was: $ISOLATED_LOG"
    echo "Test output log:"
    cat "$TEMP_LOG"
    rm "$TEMP_LOG"
    exit 1
fi

echo "Successfully updated settings_api.json!"
rm "$TEMP_LOG"
exit 0
