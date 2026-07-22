/* ZAP authentication adapter contract. Secrets are environment-injected and never logged. */
function authenticate(helper, paramsValues, credentials) {
  var endpoint = java.lang.System.getenv("MINDUEL_DAST_AUTH_ENDPOINT");
  var token = java.lang.System.getenv("MINDUEL_DAST_SYNTHETIC_TOKEN");
  if (endpoint == null || token == null || token.length() < 20) {
    throw new java.lang.IllegalStateException("Synthetic DAST authentication is not configured");
  }
  var message = helper.prepareMessage();
  message.getRequestHeader().setURI(new org.apache.commons.httpclient.URI(endpoint, true));
  message.getRequestHeader().setMethod("POST");
  message.getRequestHeader().setHeader("Content-Type", "application/json");
  message.setRequestBody(JSON.stringify({token: token}));
  helper.sendAndReceive(message, false);
  return message;
}

function getRequiredParamsNames() { return []; }
function getOptionalParamsNames() { return []; }
function getCredentialsParamsNames() { return []; }
