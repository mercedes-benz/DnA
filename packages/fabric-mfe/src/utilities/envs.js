// const parseBool = (env, defaultValue) => {
//   if (!env) {
//     return defaultValue;
//   }

//   return env.toLowerCase() === 'true';
// };

const getInjectedEnv = (key) => {
  if (window.FABRIC_INJECTED_ENVIRONMENT) {
    return window.FABRIC_INJECTED_ENVIRONMENT[key];
  }
  return undefined;
};

const getDNAInjectedEnv = (key) => {
  if (window.INJECTED_ENVIRONMENT) {
    return window.INJECTED_ENVIRONMENT[key];
  }
  return undefined;
};

// You have to go via this or directly use the process.env
// BUT using in direct statements like === will result in direct expansion in builds this means the variable is lost
// we have to make sure that the string value of process.env is placed here.
export const Envs = {
  FABRIC_API_BASEURL: getInjectedEnv('FABRIC_API_BASEURL') || process.env.FABRIC_API_BASEURL,
  ALICE_URL: getInjectedEnv('ALICE_URL') || process.env.ALICE_URL,
  API_BASEURL: getDNAInjectedEnv('API_BASEURL') || process.env.API_BASEURL,
  REPORTS_API_BASEURL: getDNAInjectedEnv('REPORTS_API_BASEURL') || process.env.REPORTS_API_BASEURL,
  STORAGE_API_BASEURL: getDNAInjectedEnv('STORAGE_API_BASEURL') || process.env.STORAGE_API_BASEURL,
  DATA_PRODUCT_API_BASEURL: getDNAInjectedEnv('DATA_PRODUCT_API_BASEURL') || process.env.DATA_PRODUCT_API_BASEURL,
  DNA_BRAND_LOGO_URL: getDNAInjectedEnv('DNA_BRAND_LOGO_URL') || process.env.DNA_BRAND_LOGO_URL,
  DNA_APP_LOGO_URL: getDNAInjectedEnv('DNA_APP_LOGO_URL') || process.env.DNA_APP_LOGO_URL,
  TOU_HTML: getInjectedEnv('TOU_HTML') || process.env.TOU_HTML,
  FABRIC_ENTITLEMENT_IGNORE: getInjectedEnv('FABRIC_ENTITLEMENT_IGNORE') || process.env.FABRIC_ENTITLEMENT_IGNORE,
  MANDATE_LEANIX_FOR_DIVISIONS: getInjectedEnv('MANDATE_LEANIX_FOR_DIVISIONS') || process.env.MANDATE_LEANIX_FOR_DIVISIONS,
  MB_INSIDE_URL: getInjectedEnv('MB_INSIDE_URL') || process.env.MB_INSIDE_URL,
  CDC_URL: getInjectedEnv('CDC_URL') || process.env.CDC_URL,
  DNA_MAIL: getInjectedEnv('DNA_MAIL') || process.env.DNA_MAIL,
  CONFLUENCE_PAGE: getInjectedEnv('CONFLUENCE_PAGE') || process.env.CONFLUENCE_PAGE,
  CDC_SIGNIN_URL: getInjectedEnv('CDC_SIGNIN_URL') || process.env.CDC_SIGNIN_URL,
  FABRIC_REPORT_URL: getInjectedEnv('FABRIC_REPORT_URL') || process.env.FABRIC_REPORT_URL,
  FABRIC_ACTIVITY_REPORT_URL: getInjectedEnv('FABRIC_ACTIVITY_REPORT_URL') || process.env.FABRIC_ACTIVITY_REPORT_URL, 
  INFORMATION_OWNER_URL: getInjectedEnv('INFORMATION_OWNER_URL') || process.env.INFORMATION_OWNER_URL,
  DATA_AT_CLOUD_URL: getInjectedEnv('DATA_AT_CLOUD_URL') || process.env.DATA_AT_CLOUD_URL,
  DDX_PRICING_URL: getInjectedEnv('DDX_PRICING_URL') || process.env.DDX_PRICING_URL,
  DDX_DOF_BASE_URL: getInjectedEnv('DDX_DOF_BASE_URL') || process.env.DDX_DOF_BASE_URL,
  SECURITY_LEVELS: (getInjectedEnv('SECURITY_LEVELS') || process.env.SECURITY_LEVELS)?.split(',').map(s => s.trim()),
  TICKET_SUPPORT_URL: getInjectedEnv('TICKET_SUPPORT_URL') || process.env.TICKET_SUPPORT_URL,
  DDX_DP_APPROVAL_MAIL: getInjectedEnv('DDX_DP_APPROVAL_MAIL') || process.env.DDX_DP_APPROVAL_MAIL,
  ADA_MAIL: getInjectedEnv('ADA_MAIL') || process.env.ADA_MAIL,
};
