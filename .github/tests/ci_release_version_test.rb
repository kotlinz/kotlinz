require 'fileutils'
require 'open3'
require 'tmpdir'
require 'yaml'

workflow = YAML.safe_load_file(File.expand_path('../workflows/ci.yml', __dir__))
step = workflow.fetch('jobs').fetch('build').fetch('steps').find do |entry|
  entry['name'] == 'Verify the Maven version matches the release tag'
end
abort 'The Maven version check must run only for tags.' unless step&.fetch('if') == "github.ref_type == 'tag'"

root = File.expand_path('../..', __dir__)
Dir.mktmpdir('release-version-', root) do |directory|
  publication = File.join(directory, 'build/publications/maven')
  FileUtils.mkdir_p(publication)
  File.write(File.join(publication, 'pom-default.xml'), <<~XML)
    <project xmlns="http://maven.apache.org/POM/4.0.0">
      <version>1.2.3</version>
    </project>
  XML

  output, status = Open3.capture2e({ 'RELEASE_TAG' => '1.2.3' }, 'bash', '-e', '-c', step.fetch('run'), chdir: directory)
  abort "The Maven version check rejected a matching tag.\n#{output}" unless status.success?

  output, status = Open3.capture2e({ 'RELEASE_TAG' => '1.2.4' }, 'bash', '-e', '-c', step.fetch('run'), chdir: directory)
  unless !status.success? && output.include?("Maven version '1.2.3' does not match release tag '1.2.4'.")
    abort "The Maven version check did not report a mismatch.\n#{output}"
  end
end
