/*
 * Copyright (c) 2017-2026 Ronald Brill
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.htmlunit.cyberneko;

import org.htmlunit.cyberneko.xerces.xni.parser.XMLConfigurationException;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLParserConfiguration;

/**
 * Pipeline component managed by {@link HTMLConfiguration}.
 */
public interface HTMLComponent {

    void reset(XMLParserConfiguration xmlParserConfiguration) throws XMLConfigurationException;

    String[] getRecognizedFeatures();

    void setFeature(String featureId, boolean state) throws XMLConfigurationException;

    String[] getRecognizedProperties();

    void setProperty(String propertyId, Object value) throws XMLConfigurationException;

    Boolean getFeatureDefault(String featureId);

    Object getPropertyDefault(String propertyId);
}
