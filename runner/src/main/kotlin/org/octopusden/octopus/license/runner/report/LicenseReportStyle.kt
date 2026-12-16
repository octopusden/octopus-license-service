package org.octopusden.octopus.license.runner.report

/** The look of the release checklist report, so both reports of a release read the same. */
internal const val LICENSE_REPORT_STYLE = """
body{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,'Helvetica Neue',Arial,sans-serif;margin:0;padding:20px;background:#f8f9fa;color:#212529;line-height:1.6}
.container{max-width:1200px;margin:0 auto;background:#fff;border-radius:8px;box-shadow:0 2px 10px rgba(0,0,0,.1);overflow:hidden}
.header{background:linear-gradient(135deg,#667eea 0%,#764ba2 100%);color:#fff;padding:30px;text-align:center}
.header h1{margin:0;font-size:2.5em;font-weight:300;overflow-wrap:anywhere}
.content{padding:30px}
.section{margin-bottom:40px}
.section-title{color:#495057;border-bottom:3px solid #007bff;padding-bottom:10px;margin-bottom:20px;text-align:center}
table{width:100%;border-collapse:collapse;margin-bottom:30px;border-radius:8px;overflow:hidden;box-shadow:0 1px 3px rgba(0,0,0,.1)}
td,th{border:1px solid #e1e5e9;padding:12px 15px;text-align:left}
th{background:#f8f9fa;font-weight:600;color:#495057;font-size:.9em;text-transform:uppercase;letter-spacing:.5px}
td{background:#fff;vertical-align:top;overflow-wrap:anywhere}
td:first-child{font-weight:600}
.info,.error{border:1px solid;margin:0 0 20px;padding:15px 20px;border-radius:6px;font-weight:500}
.info{color:#0c5460;background:#d1ecf1;border-color:#bee5eb}
.error{color:#721c24;background:#f8d7da;border-color:#f5c6cb}
td.status-success,td.status-warning,td.status-error{font-weight:600;text-align:center;white-space:nowrap}
.status-success{background:#d4edda;color:#155724}
.status-warning{background:#fff3cd;color:#856404}
.status-error{background:#f8d7da;color:#721c24}
.badge{display:inline-block;padding:0 12px;border-radius:6px}
.note{font-size:.9em;color:#6c757d;margin:0 0 10px;padding:8px;background:#f8f9fa;border-radius:4px}
details{margin-bottom:10px}
summary{cursor:pointer;padding:8px 12px;background:#e7f3ff;border:1px solid #b3d7ff;border-radius:4px;overflow-wrap:anywhere}
summary:hover{background:#d1e7ff}
details table{margin:5px 0 0;box-shadow:none}
details th{background:#e9ecef;font-size:.8em;padding:8px 10px}
details td{padding:8px 10px;font-size:.9em}
@media (max-width:768px){.container{border-radius:0}.content{padding:15px;overflow-x:auto}table{font-size:.9em}.header h1{font-size:2em}}
"""
