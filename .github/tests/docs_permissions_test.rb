require 'yaml'

workflow_path = ARGV.fetch(0, File.expand_path('../workflows/docs.yml', __dir__))
workflow = YAML.safe_load_file(workflow_path)
jobs = workflow.fetch('jobs')
build_permissions = jobs.fetch('build').fetch('permissions', workflow['permissions'])
deploy_permissions = jobs.fetch('deploy')['permissions']

unless build_permissions == { 'contents' => 'read' }
  abort 'The docs build must have only contents: read.'
end

unless deploy_permissions == { 'pages' => 'write', 'id-token' => 'write' }
  abort 'The deploy job must have only pages: write and id-token: write.'
end
