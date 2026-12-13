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
  verify_version = lambda do |tag, version = tag|
    File.write(File.join(publication, 'pom-default.xml'), <<~XML)
      <project xmlns="http://maven.apache.org/POM/4.0.0">
        <version>#{version}</version>
      </project>
    XML
    env = { 'RELEASE_TAG' => tag, 'GITHUB_WORKSPACE' => root }
    Open3.capture2e(env, 'bash', '-e', '-c', step.fetch('run'), chdir: directory)
  end

  %w[0.1.0 1.2.3 1.2.3-rc.1 1.2.3-rc.1+build.001].each do |tag|
    output, status = verify_version.call(tag)
    abort "The Maven version check rejected matching tag #{tag}.\n#{output}" unless status.success?
  end

  %w[01.2.3 1.02.3 1.2.03 1.2.3junk 1.2.3-rc.01 1.2.3+].each do |tag|
    output, status = verify_version.call(tag)
    unless !status.success? && output.include?("Release tag '#{tag}' is not a valid SemVer version.")
      abort "The Maven version check did not reject malformed tag #{tag}.\n#{output}"
    end
  end

  output, status = verify_version.call('1.2.4', '1.2.3')
  unless !status.success? && output.include?("Maven version '1.2.3' does not match release tag '1.2.4'.")
    abort "The Maven version check did not report a mismatch.\n#{output}"
  end
end
